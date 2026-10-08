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
    void ignoraValoresNegativosMasRegistraZerosEContaChamadasBloqueadas() {
        var registry = new SimpleMeterRegistry();
        try {
            var metricas = new MetricasOperacionais(registry);
            metricas.registrarGateway(MetricasOperacionais.ResultadoOperacao.BLOCKED, -1L, -2L, new BigDecimal("-0.01"));
            assertThat(registry.find("qsoft.gateway.tokens.entrada").summary()).isNull();
            assertThat(registry.find("qsoft.gateway.tokens.saida").summary()).isNull();
            assertThat(registry.find("qsoft.gateway.custo.usd").summary()).isNull();
            assertThat(registry.get("qsoft.gateway.chamadas").tag("resultado", "blocked").counter().count()).isEqualTo(1);
            metricas.registrarGateway(SUCCESS, 0L, 0L, BigDecimal.ZERO);
            for (var nome : new String[]{"qsoft.gateway.tokens.entrada", "qsoft.gateway.tokens.saida", "qsoft.gateway.custo.usd"}) {
                assertThat(registry.get(nome).summary().count()).isEqualTo(1);
                assertThat(registry.get(nome).summary().totalAmount()).isZero();
            }
        } finally { registry.close(); }
    }

    @Test
    void importacoesNuncaFicamNegativasEAlertasMantemCategoriasSeparadas() {
        var registry = new SimpleMeterRegistry();
        try {
            var metricas = new MetricasOperacionais(registry);
            metricas.concluirImportacao(ERROR);
            assertThat(registry.get("qsoft.importacoes.ativas").gauge().value()).isZero();
            metricas.iniciarImportacao();
            metricas.iniciarImportacao();
            metricas.concluirImportacao(SUCCESS);
            assertThat(registry.get("qsoft.importacoes.ativas").gauge().value()).isEqualTo(1);
            for (var categoria : MetricasOperacionais.CategoriaAlerta.values()) {
                metricas.registrarAlerta(categoria);
                assertThat(registry.get("qsoft.alertas.gerados").tag("categoria", categoria.name()).counter().count()).isEqualTo(1);
            }
        } finally { registry.close(); }
    }

    @Test
    void exigeRegistry() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new MetricasOperacionais(null))
                .isInstanceOf(NullPointerException.class);
    }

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
