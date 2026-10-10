package espm.qsoftaigovernance.ingestao.application.internal;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.governanca.application.ConsumoIaDuplicadoException;
import espm.qsoftaigovernance.governanca.application.ReferenciaConsumoIaInvalidaException;
import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.application.spi.ArquivoCsvParser;
import espm.qsoftaigovernance.ingestao.application.spi.LoteImportacaoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CANCELADO;
import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.COM_ERROS;
import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CONFIRMADO;
import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.DUPLICADO;
import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.PRONTO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.ARQUIVO_MUITO_GRANDE;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.CONFLITO_DE_REPROCESSAMENTO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.CONFLITO_NA_CONFIRMACAO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.LOTE_NAO_CANCELAVEL;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.LOTE_NAO_CONFIRMAVEL;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.LOTE_NAO_ENCONTRADO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.REQUISICAO_INVALIDA;

/** Orquestra staging e confirmação transacional sem reprocessar o arquivo original. */
@Service
public class FluxoImportacaoService implements FluxoImportacaoUseCase {

    private static final int TAMANHO_MAXIMO_ARQUIVO = 5 * 1024 * 1024;
    private static final int MAXIMO_LINHAS = 10_000;

    private final ArquivoCsvParser parser;
    private final LoteImportacaoRepository repository;
    private final RegistrarConsumoIaUseCase registrarConsumo;
    private final HistoricoImportacaoUseCase historico;
    private final Clock clock;

    public FluxoImportacaoService(
            ArquivoCsvParser parser,
            LoteImportacaoRepository repository,
            RegistrarConsumoIaUseCase registrarConsumo,
            HistoricoImportacaoUseCase historico,
            Clock clock
    ) {
        this.parser = parser;
        this.repository = repository;
        this.registrarConsumo = registrarConsumo;
        this.historico = historico;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Lote analisar(AnalisarArquivoCommand comando) {
        validarUpload(comando);
        var nomeArquivo = nomeSeguro(comando.nomeArquivo());
        var arquivo = parser.analisar(nomeArquivo, comando.conteudo(), comando.empresaId());
        var linhas = arquivo.linhas();
        validarQuantidadeLinhas(linhas);

        var hash = sha256(comando.conteudo());
        var loteAnterior = obterLoteAnterior(comando, arquivo.tipo(), arquivo.versao());
        var duplicado = persistirDuplicadoExistente(comando, nomeArquivo, arquivo, hash);
        if (duplicado != null) return duplicado;
        validarReprocessamento(comando, loteAnterior);

        var linhasValidadas = validarLinhas(comando.empresaId(), arquivo.tipo(), linhas);
        var agora = clock.instant();
        var lote = criarLote(comando, nomeArquivo, arquivo, hash, loteAnterior, linhasValidadas, agora);
        repository.salvar(lote, comando.usuarioId(), linhasValidadas);
        return resolverIdempotenciaConcorrente(comando, nomeArquivo, arquivo, hash, lote, agora);
    }

    private static void validarQuantidadeLinhas(List<Linha> linhas) {
        if (linhas.size() > MAXIMO_LINHAS) {
            throw new ImportacaoException(ARQUIVO_MUITO_GRANDE,
                    "O arquivo deve possuir no máximo 10000 linhas de dados.");
        }
    }

    private Lote persistirDuplicadoExistente(
            AnalisarArquivoCommand comando, String nomeArquivo,
            ArquivoCsvParser.Resultado arquivo, String hash
    ) {
        var loteCanonico = repository.buscarPorChaveIdempotencia(
                comando.empresaId(), arquivo.tipo(), arquivo.versao(), hash
        );
        if (loteCanonico.isEmpty()) return null;
        var duplicado = novoLoteDuplicado(comando, nomeArquivo, loteCanonico.orElseThrow());
        repository.salvar(duplicado, comando.usuarioId(), List.of());
        return duplicado;
    }

    private void validarReprocessamento(AnalisarArquivoCommand comando, Lote loteAnterior) {
        if (loteAnterior != null && repository.existeVersaoPosterior(comando.empresaId(), loteAnterior.id())) {
            throw new ImportacaoException(CONFLITO_DE_REPROCESSAMENTO,
                    "O lote anterior já possui uma versão posterior. Use a versão mais recente como referência.");
        }
    }

    private List<Linha> validarLinhas(String empresaId, TipoArquivoCsv tipo, List<Linha> linhas) {
        if (tipo != TipoArquivoCsv.AI_USAGE_LOGS) return linhas;
        var referenciasInvalidas = validarReferenciasEmLote(empresaId, linhas);
        return linhas.stream()
                .map(linha -> aplicarErrosDeReferencia(linha, referenciasInvalidas))
                .toList();
    }

    private static Lote criarLote(
            AnalisarArquivoCommand comando, String nomeArquivo, ArquivoCsvParser.Resultado arquivo,
            String hash, Lote loteAnterior, List<Linha> linhas, java.time.Instant agora
    ) {
        var validas = (int) linhas.stream().filter(Linha::valida).count();
        return new Lote(
                UUID.randomUUID().toString(), comando.empresaId(), nomeArquivo,
                arquivo.tipo(), arquivo.versao(), hash,
                loteAnterior == null ? 1 : loteAnterior.versaoProcessamento() + 1,
                loteAnterior == null ? null : loteAnterior.id(), null,
                validas == linhas.size() ? PRONTO : COM_ERROS,
                linhas.size(), validas, linhas.size() - validas, agora, null, null
        );
    }

    private Lote resolverIdempotenciaConcorrente(
            AnalisarArquivoCommand comando, String nomeArquivo, ArquivoCsvParser.Resultado arquivo,
            String hash, Lote lote, java.time.Instant agora
    ) {
        if (repository.registrarChaveIdempotencia(lote)) return lote;
        var vencedor = repository.buscarPorChaveIdempotencia(
                        comando.empresaId(), arquivo.tipo(), arquivo.versao(), hash
                )
                .orElseThrow(() -> new IllegalStateException(
                        "A chave de idempotência foi ocupada sem um lote canônico disponível."));
        repository.marcarComoDuplicado(comando.empresaId(), lote.id(), vencedor);
        return novoLoteDuplicado(comando, nomeArquivo, vencedor, lote.id(), agora);
    }

    @Override
    @Transactional(readOnly = true)
    public Preview consultarPreview(String empresaId, String loteId, int pagina, int tamanho) {
        validarPaginacao(pagina, tamanho);
        var lote = obter(empresaId, loteId);
        return new Preview(
                lote.id(), lote.status(), repository.buscarLinhas(empresaId, loteId, pagina, tamanho),
                pagina, tamanho, lote.totalLinhas(), totalPaginas(lote.totalLinhas(), tamanho)
        );
    }

    @Override
    @Transactional
    public Lote confirmar(String empresaId, String loteId) {
        var lote = obter(empresaId, loteId);
        if (lote.status() == COM_ERROS) {
            throw new ImportacaoException(LOTE_NAO_CONFIRMAVEL,
                    "O lote possui linhas inválidas e não pode ser confirmado.");
        }
        if (lote.status() == DUPLICADO) {
            throw new ImportacaoException(LOTE_NAO_CONFIRMAVEL,
                    "O arquivo já foi processado no lote " + lote.loteDuplicadoDeId() + ".");
        }
        if (lote.tipoArquivo() != TipoArquivoCsv.AI_USAGE_LOGS) {
            throw new ImportacaoException(LOTE_NAO_CONFIRMAVEL,
                    "O lote está validado e disponível para a etapa de persistência do tipo "
                            + lote.tipoArquivo().nomeArquivo() + ", ainda não executada por este fluxo.");
        }
        if (lote.status() != PRONTO) {
            throw new ImportacaoException(LOTE_NAO_CONFIRMAVEL,
                    "O lote não está disponível para confirmação.");
        }
        var agora = clock.instant();
        if (!repository.transicionar(empresaId, loteId, PRONTO, CONFIRMADO, agora)) {
            throw new ImportacaoException(LOTE_NAO_CONFIRMAVEL,
                    "O lote foi alterado por outra operação e não pode ser confirmado.");
        }
        try {
            repository.buscarLinhasValidas(empresaId, loteId).forEach(registrarConsumo::registrar);
        } catch (ConsumoIaDuplicadoException | ReferenciaConsumoIaInvalidaException exception) {
            throw new ImportacaoException(CONFLITO_NA_CONFIRMACAO,
                    "O lote não pôde ser confirmado porque os dados de destino foram alterados.");
        }
        var confirmado = new Lote(
                lote.id(), lote.empresaId(), lote.nomeArquivo(), lote.tipoArquivo(), lote.versaoEsquema(),
                lote.sha256(), lote.versaoProcessamento(), lote.loteAnteriorId(), lote.loteDuplicadoDeId(),
                CONFIRMADO,
                lote.totalLinhas(), lote.linhasValidas(), lote.linhasInvalidas(), lote.criadoEm(), agora, null
        );
        historico.atualizarLote(empresaId, confirmado);
        return confirmado;
    }

    @Override
    @Transactional
    public Lote cancelar(String empresaId, String loteId) {
        var lote = obter(empresaId, loteId);
        if (lote.status() == CONFIRMADO || lote.status() == CANCELADO || lote.status() == DUPLICADO) {
            throw new ImportacaoException(LOTE_NAO_CANCELAVEL,
                    "O lote não está disponível para cancelamento.");
        }
        var agora = clock.instant();
        if (!repository.transicionar(empresaId, loteId, lote.status(), CANCELADO, agora)) {
            throw new ImportacaoException(LOTE_NAO_CANCELAVEL,
                    "O lote foi alterado por outra operação e não pode ser cancelado.");
        }
        var cancelado = new Lote(
                lote.id(), lote.empresaId(), lote.nomeArquivo(), lote.tipoArquivo(), lote.versaoEsquema(),
                lote.sha256(), lote.versaoProcessamento(), lote.loteAnteriorId(), lote.loteDuplicadoDeId(),
                CANCELADO,
                lote.totalLinhas(), lote.linhasValidas(), lote.linhasInvalidas(), lote.criadoEm(), null, agora
        );
        historico.atualizarLote(empresaId, cancelado);
        return cancelado;
    }

    @Override
    @Transactional(readOnly = true)
    public Lote consultar(String empresaId, String loteId) {
        return obter(empresaId, loteId);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginaLotes consultarHistorico(String empresaId, int pagina, int tamanho) {
        validarPaginacao(pagina, tamanho);
        return repository.buscarHistorico(empresaId, pagina, tamanho);
    }

    private Map<String, List<String>> validarReferenciasEmLote(String empresaId, List<Linha> linhas) {
        var comandos = linhas.stream()
                .filter(Linha::valida)
                .map(Linha::consumoIa)
                .toList();
        return comandos.isEmpty() ? Map.of() : repository.validarReferencias(empresaId, comandos);
    }

    private static Linha aplicarErrosDeReferencia(Linha linha, Map<String, List<String>> errosPorUso) {
        if (!linha.valida()) {
            return linha;
        }
        var erros = errosPorUso.getOrDefault(linha.consumoIa().id(), List.of());
        return erros.isEmpty() ? linha : new Linha(linha.numero(), false, String.join(" ", erros), null, null,
                linha.chaveRegistro());
    }

    private Lote obter(String empresaId, String loteId) {
        validarIdentificador(empresaId, "empresaId", 64);
        validarIdentificador(loteId, "loteId", 36);
        return repository.buscar(empresaId, loteId)
                .orElseThrow(() -> new ImportacaoException(LOTE_NAO_ENCONTRADO,
                        "O lote de importação não foi encontrado."));
    }

    private Lote obterLoteAnterior(
            AnalisarArquivoCommand comando,
            TipoArquivoCsv tipoArquivo,
            String versaoEsquema
    ) {
        if (comando.loteAnteriorId() == null) {
            return null;
        }
        validarIdentificador(comando.loteAnteriorId(), "loteAnteriorId", 36);
        var anterior = repository.buscarParaAtualizacao(comando.empresaId(), comando.loteAnteriorId())
                .orElseThrow(() -> new ImportacaoException(LOTE_NAO_ENCONTRADO,
                        "O lote anterior não foi encontrado no tenant informado."));
        if (anterior.status() == DUPLICADO) {
            throw new ImportacaoException(CONFLITO_DE_REPROCESSAMENTO,
                    "Um lote duplicado não pode ser usado como origem de uma nova versão.");
        }
        if (anterior.tipoArquivo() != tipoArquivo || !anterior.versaoEsquema().equals(versaoEsquema)) {
            throw new ImportacaoException(CONFLITO_DE_REPROCESSAMENTO,
                    "A nova versão deve possuir o mesmo tipo de arquivo e versão de esquema do lote anterior.");
        }
        return anterior;
    }

    private Lote novoLoteDuplicado(
            AnalisarArquivoCommand comando,
            String nomeArquivo,
            Lote loteCanonico
    ) {
        return novoLoteDuplicado(
                comando, nomeArquivo, loteCanonico, UUID.randomUUID().toString(), clock.instant()
        );
    }

    private static Lote novoLoteDuplicado(
            AnalisarArquivoCommand comando,
            String nomeArquivo,
            Lote loteCanonico,
            String loteId,
            java.time.Instant criadoEm
    ) {
        return new Lote(
                loteId, comando.empresaId(), nomeArquivo, loteCanonico.tipoArquivo(),
                loteCanonico.versaoEsquema(), loteCanonico.sha256(), loteCanonico.versaoProcessamento(),
                null, loteCanonico.id(), DUPLICADO, 0, 0, 0, criadoEm, null, null
        );
    }

    private static void validarUpload(AnalisarArquivoCommand comando) {
        if (comando == null) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "Os dados do upload são obrigatórios.");
        }
        validarIdentificador(comando.empresaId(), "empresaId", 64);
        validarIdentificador(comando.usuarioId(), "usuário autenticado", 64);
        if (comando.conteudo() == null || comando.conteudo().length == 0) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O arquivo CSV é obrigatório e não pode estar vazio.");
        }
        if (comando.conteudo().length > TAMANHO_MAXIMO_ARQUIVO) {
            throw new ImportacaoException(ARQUIVO_MUITO_GRANDE, "O arquivo CSV deve possuir no máximo 5 MB.");
        }
    }

    private static String nomeSeguro(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O nome do arquivo CSV é obrigatório.");
        }
        var normalizado = nome.replace('\\', '/');
        normalizado = normalizado.substring(normalizado.lastIndexOf('/') + 1).trim();
        if (normalizado.isEmpty() || normalizado.length() > 255
                || normalizado.chars().anyMatch(Character::isISOControl)
                || !normalizado.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new ImportacaoException(REQUISICAO_INVALIDA,
                    "O arquivo deve possuir nome válido e extensão .csv.");
        }
        return normalizado;
    }

    private static void validarPaginacao(int pagina, int tamanho) {
        if (pagina < 0 || pagina > 1_000_000 || tamanho < 1 || tamanho > 100) {
            throw new ImportacaoException(REQUISICAO_INVALIDA,
                    "A página deve estar entre 0 e 1000000 e o tamanho entre 1 e 100.");
        }
    }

    private static void validarIdentificador(String valor, String campo, int tamanhoMaximo) {
        if (!FormatoIdentificador.valido(valor, tamanhoMaximo)) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O parâmetro " + campo + " é inválido.");
        }
    }

    private static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }

    private static int totalPaginas(long total, int tamanho) {
        return (int) ((total + tamanho - 1) / tamanho);
    }
}
