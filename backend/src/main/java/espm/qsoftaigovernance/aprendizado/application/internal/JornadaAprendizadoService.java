package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Pessoa;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Publicacao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Tentativa;
import espm.qsoftaigovernance.aprendizado.domain.Oferta;
import espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado;
import espm.qsoftaigovernance.aprendizado.domain.Oferta.Passo;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;
import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.NAO_ENCONTRADO;
import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.SUBMISSAO_NAO_PERMITIDA;

@Service
public class JornadaAprendizadoService implements AprendizadoUseCase {
    private static final String COLABORADOR = "COLLABORATOR";
    private static final int LIMITE_SEMANAL = 2;
    private static final int MAXIMO_TEXTO = 50_000;
    private static final int MAXIMO_CHAVE = 128;
    private static final Pattern CODIGO_TECNICA = Pattern.compile("ML-[PIG][0-9]{2}");

    private final AprendizadoRepository repositorio;
    private final EscopoEmpresaUseCase escopo;
    private final SinaisAprendizado sinais;
    private final Clock clock;

    JornadaAprendizadoService(AprendizadoRepository repositorio, EscopoEmpresaUseCase escopo,
                              SinaisAprendizado sinais, Clock clock) {
        this.repositorio = repositorio;
        this.escopo = escopo;
        this.sinais = sinais;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Painel consultar(String empresaId, Tela tela) {
        var titular = titular(empresaId);
        if (tela != null) {
            exigirTelaDoPerfil(tela, titular.perfil());
        }
        return painel(titular.pessoa(), repositorio.catalogo(titular.perfil().name()), clock.instant());
    }

    @Override
    @Transactional
    public Painel efetivarContexto(String empresaId, String usuarioAutenticado, ContextoOferta contexto) {
        var titular = titular(empresaId);
        exigirTelaDoPerfil(contexto.tela(), titular.perfil());
        var agora = clock.instant();
        if (contexto.to() != null && contexto.to().isAfter(periodo(agora).atDay(1))) {
            throw new AprendizadoException(INVALIDO);
        }
        var catalogo = repositorio.catalogo(titular.perfil().name());
        if (!catalogo.isEmpty()) {
            // Chamadas contextuais do mesmo perfil usam a primeira técnica como trava da cota.
            repositorio.bloquearLicao(catalogo.getFirst().tecnicaId());
            efetivarElegiveis(titular.pessoa(), usuarioAutenticado, catalogo, agora, contexto);
        }
        return painel(titular.pessoa(), catalogo, agora);
    }

    private static void exigirTelaDoPerfil(Tela tela, PapelAcesso perfil) {
        if (tela.perfil() != perfil) {
            throw new AcessoEmpresaNegadoException();
        }
    }

    private void efetivarElegiveis(Pessoa pessoa, String usuario, List<Licao> catalogo, Instant agora,
                                   ContextoOferta contexto) {
        var historico = repositorio.ofertas(pessoa);
        int vagas = LIMITE_SEMANAL - (int) historico.stream().map(Publicacao::oferta)
                .filter(item -> item.regraId() != null && item.oferecidaEm().isAfter(agora.minus(7, ChronoUnit.DAYS)))
                .count();
        if (vagas <= 0) {
            return;
        }
        var regras = repositorio.regras(pessoa.empresaId()).stream()
                .sorted(Comparator.comparingInt(JornadaAprendizadoService::ordem)
                        .thenComparing(Comparator.comparingInt(Regra::precedencia).reversed()))
                .toList();
        var inicioMes = inicio(periodo(agora));
        for (var regra : regras) {
            var candidata = catalogo.stream().filter(licao -> licao.tecnicaId().equals(regra.tecnicaId())).findFirst();
            if (candidata.isPresent() && ofertarContextual(pessoa, usuario, candidata.get(), regra, inicioMes, agora, contexto)) {
                vagas--;
                if (vagas == 0) {
                    break;
                }
            }
        }
    }

    private boolean ofertarContextual(Pessoa pessoa, String usuario, Licao licao, Regra regra,
                                     Instant inicioMes, Instant agora, ContextoOferta contexto) {
        if (!sinais.dispara(regra, licao, pessoa.empresaId(), usuario, inicioMes, agora, contexto)) {
            return false;
        }
        repositorio.bloquearLicao(licao.tecnicaId());
        if (ofertaQueImpedeNovoCiclo(pessoa, ultimaDaTecnica(pessoa, licao), agora).isPresent()) {
            return false;
        }
        criar(pessoa, licao, regra.id(), agora);
        return true;
    }

    private static int ordem(Regra regra) {
        return switch (regra.tipo()) {
            case "OCORRENCIA" -> 0;
            case "INDICADOR" -> 1;
            default -> 2;
        };
    }

    @Override
    @Transactional
    public Resumo pedir(String empresaId, String codigoTecnica) {
        var titular = titular(empresaId);
        exigirTelaDoPerfil(Tela.PAINEL_COLABORADOR, titular.perfil());
        var pessoa = titular.pessoa();
        if (codigoTecnica == null || !CODIGO_TECNICA.matcher(codigoTecnica).matches()) {
            throw new AprendizadoException(INVALIDO);
        }
        var licao = repositorio.catalogo(COLABORADOR).stream()
                .filter(item -> item.codigo().equals(codigoTecnica)).findFirst()
                .orElseThrow(() -> new AprendizadoException(NAO_ENCONTRADO));
        repositorio.bloquearLicao(licao.tecnicaId());
        var agora = clock.instant();
        var impedimento = ofertaQueImpedeNovoCiclo(pessoa, ultimaDaTecnica(pessoa, licao), agora);
        if (impedimento.isEmpty()) {
            return resumo(criar(pessoa, licao, null, agora), agora);
        }
        var existente = impedimento.get();
        if (estado(existente.oferta(), agora) == Estado.DISPENSADA) {
            throw new AprendizadoException(SUBMISSAO_NAO_PERMITIDA);
        }
        return resumo(existente, agora);
    }

    @Override
    @Transactional(readOnly = true)
    public Detalhe detalhar(String empresaId, UUID ofertaId) {
        var pessoa = pessoa(empresaId);
        var item = buscar(pessoa, ofertaId);
        var licao = item.licao();
        var resumo = resumo(item, clock.instant());
        return new Detalhe(ofertaId, licao.codigo(), licao.titulo(), resumo.estado(),
                licao.teoria(), licao.conceito(), licao.pratica(), licao.desafio(),
                repositorio.passos(ofertaId).stream().map(Enum::name).toList(),
                resumo.tentativasRestantes(), licao.duracao(), licao.origem(),
                repositorio.politica(licao.tecnicaId(), empresaId).orElse(null));
    }

    @Override
    @Transactional
    public void registrarPasso(String empresaId, UUID ofertaId, String nomePasso) {
        var pessoa = pessoa(empresaId);
        var item = bloquear(pessoa, ofertaId);
        var passo = passo(nomePasso);
        var vistos = repositorio.passos(ofertaId);
        if (vistos.contains(passo)) {
            return;
        }
        var agora = clock.instant();
        var estado = estado(item.oferta(), agora);
        if ((estado != Estado.OFERECIDA && estado != Estado.INICIADA) || passo.ordinal() != vistos.size()) {
            throw new AprendizadoException(SUBMISSAO_NAO_PERMITIDA);
        }
        repositorio.registrarPasso(ofertaId, passo, agora);
        if (estado == Estado.OFERECIDA) {
            repositorio.atualizarEstado(pessoa, ofertaId, Estado.INICIADA);
        }
        concluirSeCompleta(item, pessoa, vistos.size() + 1, repositorio.tentativas(ofertaId).size());
    }

    @Override
    @Transactional
    public void dispensar(String empresaId, UUID ofertaId) {
        var pessoa = pessoa(empresaId);
        var item = bloquear(pessoa, ofertaId);
        var estado = estado(item.oferta(), clock.instant());
        if (estado == Estado.DISPENSADA) {
            return;
        }
        if (estado != Estado.OFERECIDA && estado != Estado.INICIADA) {
            throw new AprendizadoException(SUBMISSAO_NAO_PERMITIDA);
        }
        repositorio.atualizarEstado(pessoa, ofertaId, Estado.DISPENSADA);
    }

    @Override
    @Transactional
    public Avaliacao avaliar(String empresaId, UUID ofertaId, String chave, String texto) {
        var pessoa = pessoa(empresaId);
        validarEnvio(chave, texto);
        var item = bloquear(pessoa, ofertaId);
        var tentativas = repositorio.tentativas(ofertaId);
        String identificador = identificarChave(chave);
        var repetida = tentativas.stream().filter(tentativa -> tentativa.chave().equals(identificador)).findFirst();
        if (repetida.isPresent()) {
            return avaliacao(item, repetida.get());
        }
        var agora = clock.instant();
        if (!item.oferta().aceitaAvaliacao(estado(item.oferta(), agora), tentativas.size())) {
            throw new AprendizadoException(SUBMISSAO_NAO_PERMITIDA);
        }
        var resultado = item.licao().rubrica().avaliar(texto);
        var nova = new Tentativa(tentativas.size() + 1, identificador, resultado.aprovado(),
                resultado.atendidos(), resultado.naoAtendidos(), agora);
        repositorio.registrarTentativa(ofertaId, nova);
        concluirSeCompleta(item, pessoa, repositorio.passos(ofertaId).size(), nova.numero());
        return resposta(nova, resultado.feedback());
    }

    private void concluirSeCompleta(Publicacao item, Pessoa pessoa, int vistos, int avaliados) {
        if (item.oferta().estado() == Estado.CONCLUIDA || vistos != Passo.values().length || avaliados == 0) {
            return;
        }
        registrarSnapshot(item, pessoa);
        repositorio.atualizarEstado(pessoa, item.oferta().id(), Estado.CONCLUIDA);
    }

    private void registrarSnapshot(Publicacao item, Pessoa pessoa) {
        if (item.oferta().regraId() == null) {
            return;
        }
        repositorio.regraDaOferta(item.oferta().regraId()).filter(regra -> "INDICADOR".equals(regra.tipo()))
                .ifPresent(regra -> {
                    var mes = YearMonth.parse(item.oferta().periodo());
                    var leituras = sinais.ler(pessoa.empresaId(), inicio(mes.minusMonths(1)), inicio(mes));
                    var campos = regra.condicoes().stream().map(Condicao::indicador).toList();
                    var selecionadas = new java.util.LinkedHashMap<>(leituras);
                    selecionadas.keySet().retainAll(campos);
                    repositorio.registrarSnapshot(item.oferta().id(), selecionadas);
                });
    }

    @Override
    @Transactional
    public void registrarUtilidade(String empresaId, UUID ofertaId, Integer nota) {
        var pessoa = pessoa(empresaId);
        if (nota == null || nota < 1 || nota > 5) {
            throw new AprendizadoException(INVALIDO);
        }
        var item = bloquear(pessoa, ofertaId);
        if (item.oferta().estado() != Estado.CONCLUIDA) {
            throw new AprendizadoException(SUBMISSAO_NAO_PERMITIDA);
        }
        repositorio.registrarUtilidade(ofertaId, nota, clock.instant());
    }

    private static void validarEnvio(String chave, String texto) {
        if (chave == null || chave.isBlank() || chave.length() > MAXIMO_CHAVE
                || texto == null || texto.isBlank() || texto.length() > MAXIMO_TEXTO) {
            throw new AprendizadoException(INVALIDO);
        }
    }

    private static String identificarChave(String chave) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(chave.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException erro) {
            throw new IllegalStateException("SHA-256 indisponível", erro);
        }
    }

    private static Passo passo(String nome) {
        try {
            return Passo.valueOf(nome);
        } catch (IllegalArgumentException erro) {
            throw new AprendizadoException(INVALIDO);
        }
    }

    private Pessoa pessoa(String empresaId) {
        return titular(empresaId).pessoa();
    }

    private Titular titular(String empresaId) {
        var identidade = escopo.exigirAprendizado(empresaId);
        return new Titular(new Pessoa(empresaId, identidade.funcionarioId()), identidade.perfil());
    }

    private record Titular(Pessoa pessoa, PapelAcesso perfil) { }

    private Publicacao bloquear(Pessoa pessoa, UUID id) {
        if (!repositorio.bloquearOferta(pessoa, id)) {
            throw new AprendizadoException(NAO_ENCONTRADO);
        }
        return buscar(pessoa, id);
    }

    private Publicacao buscar(Pessoa pessoa, UUID id) {
        return repositorio.buscar(pessoa, id).orElseThrow(() -> new AprendizadoException(NAO_ENCONTRADO));
    }

    private Optional<Publicacao> ultimaDaTecnica(Pessoa pessoa, Licao licao) {
        return repositorio.ofertas(pessoa).stream()
                .filter(oferta -> oferta.licao().codigo().equals(licao.codigo())).findFirst();
    }

    private Optional<Publicacao> ofertaQueImpedeNovoCiclo(Pessoa pessoa, Optional<Publicacao> ultima, Instant agora) {
        if (ultima.isEmpty()) {
            return Optional.empty();
        }
        var anterior = ultima.get().oferta();
        if (!permiteNovoCiclo(anterior, agora)) {
            return ultima;
        }
        if (!anterior.aberta()) {
            return Optional.empty();
        }

        // Revalida a expiração sob a mesma trava usada para registrar progresso.
        var atual = bloquear(pessoa, anterior.id());
        var bloqueada = atual.oferta();
        if (!permiteNovoCiclo(bloqueada, agora)) {
            return Optional.of(atual);
        }
        if (bloqueada.aberta()) {
            repositorio.atualizarEstado(pessoa, bloqueada.id(), Estado.EXPIRADA);
        }
        return Optional.empty();
    }

    private boolean permiteNovoCiclo(Oferta oferta, Instant agora) {
        return switch (estado(oferta, agora)) {
            case OFERECIDA, INICIADA -> false;
            case DISPENSADA -> !oferta.periodo().equals(periodo(agora).toString());
            case CONCLUIDA -> permiteReofertaConcluida(oferta, agora);
            case EXPIRADA -> true;
        };
    }

    private boolean permiteReofertaConcluida(Oferta oferta, Instant agora) {
        var tentativas = repositorio.tentativas(oferta.id());
        if (tentativas.stream().anyMatch(Tentativa::aprovada)) {
            return !oferta.oferecidaEm().plus(30, ChronoUnit.DAYS).isAfter(agora);
        }
        return !repositorio.ultimaInteracao(oferta).plus(7, ChronoUnit.DAYS).isAfter(agora);
    }

    private Estado estado(Oferta oferta, Instant agora) {
        return oferta.aberta() ? oferta.estadoEm(agora, repositorio.ultimaInteracao(oferta)) : oferta.estado();
    }

    private Publicacao criar(Pessoa pessoa, Licao licao, UUID regraId, Instant agora) {
        var oferta = new Oferta(UUID.randomUUID(), licao.id(), regraId, Estado.OFERECIDA,
                agora, periodo(agora).toString());
        repositorio.inserir(pessoa, oferta);
        return new Publicacao(oferta, licao);
    }

    private Painel painel(Pessoa pessoa, List<Licao> catalogo, Instant agora) {
        var ofertas = repositorio.ofertas(pessoa).stream().map(item -> resumo(item, agora))
                .filter(item -> !"DISPENSADA".equals(item.estado()) && !"EXPIRADA".equals(item.estado())).toList();
        return new Painel(ofertas, catalogo.stream().map(licao -> new Tecnica(licao.codigo(), licao.titulo())).toList());
    }

    private Resumo resumo(Publicacao item, Instant agora) {
        var oferta = item.oferta();
        return new Resumo(oferta.id(), item.licao().codigo(), item.licao().titulo(), estado(oferta, agora).name(),
                Oferta.LIMITE_TENTATIVAS - repositorio.tentativas(oferta.id()).size());
    }

    private static Avaliacao avaliacao(Publicacao item, Tentativa tentativa) {
        return resposta(tentativa, item.licao().rubrica().feedbackPara(tentativa.naoAtendidos()));
    }

    private static Avaliacao resposta(Tentativa tentativa, List<String> feedback) {
        return new Avaliacao(tentativa.aprovada() ? "APROVADO" : "NAO_APROVADO", tentativa.atendidos(),
                tentativa.naoAtendidos(), feedback, Oferta.LIMITE_TENTATIVAS - tentativa.numero());
    }

    private static YearMonth periodo(Instant instante) {
        return YearMonth.from(instante.atOffset(ZoneOffset.UTC));
    }

    private static Instant inicio(YearMonth mes) {
        return mes.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
}
