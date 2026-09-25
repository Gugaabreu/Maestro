package espm.qsoftaigovernance.gatewayia.application.internal;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.AutorizadorModeloIa;
import espm.qsoftaigovernance.gatewayia.application.AvaliadorPoliticasIa;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.RegistrarBloqueioIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.RegistradorAlertaGovernanca;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaVioladaException;
import espm.qsoftaigovernance.gatewayia.application.spi.MetadadoUsoIaRepository;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.Status;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais.ResultadoOperacao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

/** Mantém o caso de uso desacoplado do fornecedor selecionado. */
@Service
public class GerarRespostaIaService implements GerarRespostaIaUseCase, RegistrarBloqueioIaUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(GerarRespostaIaService.class);

    private final ProvedorIa provedor;
    private final MetadadoUsoIaRepository metadados;
    private final Clock clock;
    private final AutorizadorModeloIa autorizador;
    private final AvaliadorPoliticasIa avaliadorPoliticas;
    private final RegistradorAlertaGovernanca alertas;
    private final MetricasOperacionais metricas;

    @Autowired
    public GerarRespostaIaService(
            ProvedorIa provedor,
            MetadadoUsoIaRepository metadados,
            Clock clock,
            AutorizadorModeloIa autorizador,
            AvaliadorPoliticasIa avaliadorPoliticas,
            RegistradorAlertaGovernanca alertas,
            MetricasOperacionais metricas
    ) {
        this.provedor = Objects.requireNonNull(provedor, "O provedor de IA é obrigatório");
        this.metadados = Objects.requireNonNull(metadados, "O repositório de metadados é obrigatório");
        this.clock = Objects.requireNonNull(clock, "O relógio é obrigatório");
        this.autorizador = Objects.requireNonNull(autorizador, "O autorizador de modelos é obrigatório");
        this.avaliadorPoliticas = Objects.requireNonNull(avaliadorPoliticas, "O avaliador de políticas é obrigatório");
        this.alertas = Objects.requireNonNull(alertas, "O registrador de alertas é obrigatório");
        this.metricas = Objects.requireNonNull(metricas, "As métricas operacionais são obrigatórias");
    }

    @Override
    public RespostaIa gerar(ContextoUsoIa contexto, SolicitacaoIa solicitacao) {
        return TraceContext.noModulo("gatewayia", () -> gerarNoModulo(contexto, solicitacao));
    }

    private RespostaIa gerarNoModulo(ContextoUsoIa contexto, SolicitacaoIa solicitacao) {
        Objects.requireNonNull(contexto, "O contexto de uso é obrigatório");
        Objects.requireNonNull(solicitacao, "A solicitação de IA é obrigatória");
        var identificacao = provedor.identificar(solicitacao);
        var inicioNanos = System.nanoTime();
        LOGGER.atInfo()
                .addKeyValue("event", "ai_gateway_started")
                .log("Processamento do Gateway de IA iniciado");
        try {
            autorizador.exigirAutorizado(
                    contexto.tenantId(), solicitacao.ferramentaId(), solicitacao.modeloId(),
                    identificacao.provedor(), identificacao.modelo());
        } catch (ModeloNaoAutorizadoException | ModeloCatalogoNaoEncontradoException exception) {
            try {
                alertas.registrarModeloNaoAutorizado(contexto, solicitacao);
                registrarBloqueio(contexto, identificacao.provedor(), identificacao.modelo());
            } catch (RuntimeException auditoriaIndisponivel) {
                exception.addSuppressed(auditoriaIndisponivel);
            }
            logarConclusao("blocked", inicioNanos, exception.getClass());
            metricas.registrarGateway(ResultadoOperacao.BLOCKED, null, null, null);
            throw exception;
        }
        try {
            avaliadorPoliticas.avaliar(contexto, solicitacao);
        } catch (PoliticaVioladaException exception) {
            try {
                registrarBloqueio(contexto, identificacao.provedor(), identificacao.modelo());
            } catch (RuntimeException auditoriaIndisponivel) {
                exception.addSuppressed(auditoriaIndisponivel);
            }
            logarConclusao("blocked", inicioNanos, exception.getClass());
            metricas.registrarGateway(ResultadoOperacao.BLOCKED, null, null, null);
            throw exception;
        }

        try {
            var resposta = provedor.gerar(solicitacao);
            metadados.salvar(new MetadadoUsoIa(
                    UUID.randomUUID(),
                    clock.instant(),
                    contexto.tenantId(),
                    contexto.usuarioId(),
                    resposta.provedor(),
                    resposta.modelo(),
                    resposta.usoTokens() == null ? null : resposta.usoTokens().entrada(),
                    resposta.usoTokens() == null ? null : resposta.usoTokens().saida(),
                    resposta.custoUsd(),
                    milissegundos(resposta.latencia()),
                    mapearStatus(resposta.resultado()),
                    null,
                    null,
                    contexto.categoriaRisco(),
                    resposta.requisicaoId()
            ));
            logarConclusao("success", inicioNanos, null);
            metricas.registrarGateway(ResultadoOperacao.SUCCESS,
                    resposta.usoTokens() == null ? null : resposta.usoTokens().entrada(),
                    resposta.usoTokens() == null ? null : resposta.usoTokens().saida(),
                    resposta.custoUsd());
            return resposta;
        } catch (FalhaProvedorIaException exception) {
            metadados.salvar(new MetadadoUsoIa(
                    UUID.randomUUID(),
                    clock.instant(),
                    contexto.tenantId(),
                    contexto.usuarioId(),
                    identificacao.provedor(),
                    identificacao.modelo(),
                    null,
                    null,
                    null,
                    milissegundosDesde(inicioNanos),
                    Status.ERRO,
                    exception.tipo().name(),
                    exception.codigoExterno(),
                    contexto.categoriaRisco(),
                    exception.requisicaoExternaId()
            ));
            logarConclusao("error", inicioNanos, exception.getClass());
            metricas.registrarGateway(ResultadoOperacao.ERROR, null, null, null);
            throw exception;
        } catch (RuntimeException exception) {
            logarConclusao("error", inicioNanos, exception.getClass());
            metricas.registrarGateway(ResultadoOperacao.ERROR, null, null, null);
            throw exception;
        }
    }

    private static void logarConclusao(String resultado, long inicioNanos, Class<?> tipoErro) {
        var evento = LOGGER.atInfo()
                .addKeyValue("event", "ai_gateway_completed")
                .addKeyValue("durationMs", (System.nanoTime() - inicioNanos) / 1_000_000)
                .addKeyValue("result", resultado);
        if (tipoErro != null) {
            evento.addKeyValue("errorType", tipoErro.getSimpleName());
        }
        evento.log("Processamento do Gateway de IA concluído");
    }

    private static Status mapearStatus(Resultado resultado) {
        return switch (resultado) {
            case CONCLUIDA -> Status.CONCLUIDA;
            case RECUSADA -> Status.RECUSADA;
            case INCOMPLETA -> Status.INCOMPLETA;
        };
    }

    private static BigDecimal milissegundosDesde(long inicioNanos) {
        return milissegundos(Duration.ofNanos(System.nanoTime() - inicioNanos));
    }

    private static BigDecimal milissegundos(Duration duracao) {
        return BigDecimal.valueOf(duracao.toNanos())
                .movePointLeft(6)
                .setScale(3, RoundingMode.HALF_UP);
    }

    @Override
    public void registrarBloqueio(ContextoUsoIa contexto, String provedor, String modelo) {
        Objects.requireNonNull(contexto, "O contexto de uso é obrigatório");
        metadados.salvar(new MetadadoUsoIa(
                UUID.randomUUID(),
                clock.instant(),
                contexto.tenantId(),
                contexto.usuarioId(),
                provedor,
                modelo,
                null,
                null,
                null,
                null,
                Status.BLOQUEADA,
                null,
                null,
                contexto.categoriaRisco(),
                null
        ));
    }
}
