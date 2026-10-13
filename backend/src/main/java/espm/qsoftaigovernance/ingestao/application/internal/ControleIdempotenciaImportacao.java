package espm.qsoftaigovernance.ingestao.application.internal;

import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.DUPLICADO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.CONFLITO_DE_REPROCESSAMENTO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.LOTE_NAO_ENCONTRADO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.REQUISICAO_INVALIDA;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.AnalisarArquivoCommand;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Lote;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.application.spi.ArquivoCsvParser;
import espm.qsoftaigovernance.ingestao.application.spi.LoteImportacaoRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Mantém as regras de deduplicação, versão e concorrência dos lotes de importação. */
final class ControleIdempotenciaImportacao {

    private final LoteImportacaoRepository repository;
    private final Clock clock;

    ControleIdempotenciaImportacao(LoteImportacaoRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    Lote obterLoteAnterior(AnalisarArquivoCommand comando, TipoArquivoCsv tipoArquivo, String versaoEsquema) {
        if (comando.loteAnteriorId() == null) {
            return null;
        }
        validarIdentificador(comando.loteAnteriorId());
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

    Lote persistirDuplicadoExistente(
            AnalisarArquivoCommand comando, String nomeArquivo, ArquivoCsvParser.Resultado arquivo, String hash
    ) {
        var loteCanonico = repository.buscarPorChaveIdempotencia(
                comando.empresaId(), arquivo.tipo(), arquivo.versao(), hash
        );
        if (loteCanonico.isEmpty()) {
            return null;
        }
        var duplicado = novoLoteDuplicado(comando, nomeArquivo, loteCanonico.orElseThrow());
        repository.salvar(duplicado, comando.usuarioId(), List.of());
        return duplicado;
    }

    void validarReprocessamento(AnalisarArquivoCommand comando, Lote loteAnterior) {
        if (loteAnterior != null && repository.existeVersaoPosterior(comando.empresaId(), loteAnterior.id())) {
            throw new ImportacaoException(CONFLITO_DE_REPROCESSAMENTO,
                    "O lote anterior já possui uma versão posterior. Use a versão mais recente como referência.");
        }
    }

    Lote resolverConcorrencia(
            AnalisarArquivoCommand comando, String nomeArquivo, ArquivoCsvParser.Resultado arquivo,
            String hash, Lote lote, Instant agora
    ) {
        if (repository.registrarChaveIdempotencia(lote)) {
            return lote;
        }
        var vencedor = repository.buscarPorChaveIdempotencia(
                        comando.empresaId(), arquivo.tipo(), arquivo.versao(), hash
                )
                .orElseThrow(() -> new IllegalStateException(
                        "A chave de idempotência foi ocupada sem um lote canônico disponível."));
        repository.marcarComoDuplicado(comando.empresaId(), lote.id(), vencedor);
        return novoLoteDuplicado(comando, nomeArquivo, vencedor, lote.id(), agora);
    }

    private Lote novoLoteDuplicado(AnalisarArquivoCommand comando, String nomeArquivo, Lote loteCanonico) {
        return novoLoteDuplicado(comando, nomeArquivo, loteCanonico, UUID.randomUUID().toString(), clock.instant());
    }

    private static Lote novoLoteDuplicado(
            AnalisarArquivoCommand comando, String nomeArquivo, Lote loteCanonico, String loteId, Instant criadoEm
    ) {
        return new Lote(
                loteId, comando.empresaId(), nomeArquivo, loteCanonico.tipoArquivo(),
                loteCanonico.versaoEsquema(), loteCanonico.sha256(), loteCanonico.versaoProcessamento(),
                null, loteCanonico.id(), DUPLICADO, 0, 0, 0, criadoEm, null, null
        );
    }

    private static void validarIdentificador(String loteAnteriorId) {
        if (!FormatoIdentificador.valido(loteAnteriorId, 36)) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O parâmetro loteAnteriorId é inválido.");
        }
    }
}
