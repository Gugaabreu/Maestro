package espm.qsoftaigovernance.governanca;

import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static espm.qsoftaigovernance.governanca.application.MetricasOperacionais.CategoriaAlerta.LIMITE_CUSTO;
import static espm.qsoftaigovernance.governanca.application.MetricasOperacionais.ResultadoOperacao.ERROR;
import static espm.qsoftaigovernance.governanca.application.MetricasOperacionais.ResultadoOperacao.SUCCESS;

import static org.assertj.core.api.Assertions.assertThat;

class MetricasOperacionaisTests {

    @Test
    void registraGatewayImportacoesEAlertasSemConteudoSensivel() {
        var registry = new SimpleMeterRegistry();
        var metricas = new MetricasOperacionais(registry);

        metricas.registrarGateway(SUCCESS, 120L, 30L, new BigDecimal("0.0042"));
        metricas.registrarGateway(ERROR, null, null, null);
        metricas.iniciarImportacao();
        assertThat(registry.get("qsoft.importacoes.ativas").gauge().value()).isEqualTo(1);
        metricas.concluirImportacao(SUCCESS);
        metricas.registrarAlerta(LIMITE_CUSTO);

        assertThat(registry.get("qsoft.gateway.chamadas").tag("resultado", "success").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("qsoft.gateway.chamadas").tag("resultado", "error").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("qsoft.gateway.tokens.entrada").summary().totalAmount()).isEqualTo(120);
        assertThat(registry.get("qsoft.gateway.tokens.saida").summary().totalAmount()).isEqualTo(30);
        assertThat(registry.get("qsoft.gateway.custo.usd").summary().totalAmount()).isEqualTo(0.0042);
        assertThat(registry.get("qsoft.importacoes.tentativas").tag("resultado", "success").counter().count())
                .isEqualTo(1);
        assertThat(registry.get("qsoft.alertas.gerados").tag("categoria", "LIMITE_CUSTO").counter().count())
                .isEqualTo(1);
        assertThat(registry.getMeters()).allSatisfy(medidor -> {
            var identificador = medidor.getId().toString();
            assertThat(identificador).doesNotContain("prompt", "resposta", "senha", "Bearer", "sk-");
        });
    }
}
