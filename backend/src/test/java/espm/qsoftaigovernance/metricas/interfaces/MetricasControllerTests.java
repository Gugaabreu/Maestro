package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MetricasControllerTests {

    private final ConsultarMetricasMvpUseCase metricas = mock(ConsultarMetricasMvpUseCase.class);
    private final EscopoEmpresaUseCase escopo = mock(EscopoEmpresaUseCase.class);
    private final AuditarConsultaPrivilegiadaUseCase auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
    private MockMvc http;

    @BeforeEach
    void preparar() {
        var relogio = Clock.fixed(Instant.parse("2026-08-15T12:00:00Z"), ZoneOffset.UTC);
        http = MockMvcBuilders.standaloneSetup(new MetricasController(metricas, escopo, auditoria, relogio))
                .setControllerAdvice(new MetricasExceptionHandler())
                .build();
        when(escopo.exigirConsultaMetricas(eq("EMP-1"), nullable(String.class)))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null));
        when(metricas.consultar(eq("EMP-1"), any())).thenReturn(resultadoDisponivel());
    }

    @Test
    void consultaComPeriodoPadraoRetornaSomenteResumoSeguroDasMetricasDisponiveis() throws Exception {
        var resposta = http.perform(get("/api/v1/empresas/EMP-1/metricas").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.formulaVersion").value("1.0-rc5"))
                .andExpect(jsonPath("$.periodo.inicioInclusivo").value("2026-07-01T00:00:00"))
                .andExpect(jsonPath("$.periodo.fimExclusivo").value("2026-08-01T00:00:00"))
                .andExpect(jsonPath("$.metricas.length()").value(10))
                .andExpect(jsonPath("$.metricas[0].metricId").value("MET-01"))
                .andExpect(jsonPath("$.metricas[0].regra").doesNotExist())
                .andExpect(jsonPath("$.metricas[0].cobertura.total").value(10))
                .andExpect(jsonPath("$.metricas[9].metricId").value("MET-10"))
                .andReturn();

        var consulta = ArgumentCaptor.forClass(espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca.class);
        verify(metricas).consultar(eq("EMP-1"), consulta.capture());
        assertThat(consulta.getValue().inicioInclusivo()).isEqualTo(LocalDateTime.of(2026, 7, 1, 0, 0));
        assertThat(consulta.getValue().fimExclusivo()).isEqualTo(LocalDateTime.of(2026, 8, 1, 0, 0));
        assertThat(resposta.getResponse().getContentAsString())
                .doesNotContain("evidencias", "prompt", "resposta", "Bearer", "api_key");
    }

    @Test
    void gestorRecebeDepartamentoAutorizadoMesmoSemInformarOFiltro() throws Exception {
        when(escopo.exigirConsultaMetricas("EMP-1", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP-1"));

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00"))
                .andExpect(status().isOk());

        var consulta = ArgumentCaptor.forClass(espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca.class);
        verify(metricas).consultar(eq("EMP-1"), consulta.capture());
        assertThat(consulta.getValue().departamentoId()).isEqualTo("DEP-1");
    }

    @Test
    void colaboradorRecebeUsuarioEDepartamentoImpostosPeloBackend() throws Exception {
        when(escopo.exigirConsultaMetricas("EMP-1", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas("USER-1", null, "DEP-1", null));

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00"))
                .andExpect(status().isOk());

        var consulta = ArgumentCaptor.forClass(espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca.class);
        verify(metricas).consultar(eq("EMP-1"), consulta.capture());
        assertThat(consulta.getValue().funcionarioId()).isEqualTo("USER-1");
        assertThat(consulta.getValue().departamentoId()).isNull();
    }

    @Test
    void encaminhaPeriodoEFiltroDeFerramentaAutorizadosAoCasoDeUso() throws Exception {
        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00")
                        .param("ferramentaId", "TOOL-1"))
                .andExpect(status().isOk());

        var consulta = ArgumentCaptor.forClass(espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca.class);
        verify(metricas).consultar(eq("EMP-1"), consulta.capture());
        assertThat(consulta.getValue().inicioInclusivo()).isEqualTo(LocalDateTime.of(2026, 7, 1, 0, 0));
        assertThat(consulta.getValue().fimExclusivo()).isEqualTo(LocalDateTime.of(2026, 8, 1, 0, 0));
        assertThat(consulta.getValue().ferramentaId()).isEqualTo("TOOL-1");
    }

    @Test
    void administradorPodeAplicarFiltroDeDepartamentoExplicito() throws Exception {
        when(escopo.exigirConsultaMetricas("EMP-1", "DEP-2"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP-2", null, null));

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00")
                        .param("departamentoId", "DEP-2"))
                .andExpect(status().isOk());

        var consulta = ArgumentCaptor.forClass(espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca.class);
        verify(metricas).consultar(eq("EMP-1"), consulta.capture());
        assertThat(consulta.getValue().departamentoId()).isEqualTo("DEP-2");
    }

    @Test
    void administradorDaPlataformaEAuditadoSomenteDepoisDaConsultaConcluida() throws Exception {
        when(escopo.exigirConsultaMetricas("EMP-1", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, "PLATFORM-1"));

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00"))
                .andExpect(status().isOk());

        var ordem = inOrder(metricas, auditoria);
        ordem.verify(metricas).consultar(eq("EMP-1"), any());
        ordem.verify(auditoria).registrarPermitido(
                "PLATFORM-1", null, "EMP-1", "metrics-platform-admin-scope"
        );
    }

    @Test
    void consultaPrivilegiadaFalhaFechadaENaoRegistraSucessoPrematuro() {
        when(escopo.exigirConsultaMetricas("EMP-1", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, "PLATFORM-1"));
        when(metricas.consultar(eq("EMP-1"), any())).thenThrow(new IllegalStateException("consulta indisponivel"));

        assertThatThrownBy(() -> http.perform(get("/api/v1/empresas/EMP-1/metricas")))
                .hasCauseInstanceOf(IllegalStateException.class);
        verify(auditoria, never()).registrarPermitido(
                "PLATFORM-1", null, "EMP-1", "metrics-platform-admin-scope"
        );

        when(metricas.consultar(eq("EMP-1"), any())).thenReturn(resultadoDisponivel());
        doThrow(new IllegalStateException("auditoria indisponivel")).when(auditoria)
                .registrarPermitido("PLATFORM-1", null, "EMP-1", "metrics-platform-admin-scope");
        assertThatThrownBy(() -> http.perform(get("/api/v1/empresas/EMP-1/metricas")))
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejeitaPeriodoIncompletoOuDepartamentoForaDoEscopoDoGestor() throws Exception {
        http.perform(get("/api/v1/empresas/EMP-1/metricas").param("inicio", "2026-07-01T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));

        when(escopo.exigirConsultaMetricas("EMP-1", "DEP-2"))
                .thenThrow(new AcessoEmpresaNegadoException());
        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00")
                        .param("departamentoId", "DEP-2"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACESSO_NEGADO"));
    }

    @Test
    void rejeitaInicioAusenteEIntervaloSemOrdemCronologica() throws Exception {
        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("fim", "2026-08-01T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-08-01T00:00:00")
                        .param("fim", "2026-07-01T00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));
    }

    @Test
    void rejeitaIdentificadorDeEmpresaAcimaDoLimiteDoContrato() throws Exception {
        http.perform(get("/api/v1/empresas/{empresaId}/metricas", "E".repeat(65)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));
    }

    @Test
    void rejeitaFiltrosVaziosAntesDeConsultarEscopoOrganizacional() throws Exception {
        http.perform(get("/api/v1/empresas/EMP-1/metricas").param("departamentoId", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));
        http.perform(get("/api/v1/empresas/EMP-1/metricas").param("ferramentaId", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CONSULTA_METRICAS_INVALIDA"));

        verify(escopo, never()).exigirConsultaMetricas("EMP-1", " ");
    }

    @Test
    void ausenciaDeDenominadorEDevolvidaComoIndisponivelENaoComoZero() throws Exception {
        when(metricas.consultar(eq("EMP-1"), any())).thenReturn(resultadoIndisponivel());

        http.perform(get("/api/v1/empresas/EMP-1/metricas")
                        .param("inicio", "2026-07-01T00:00:00")
                        .param("fim", "2026-08-01T00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metricas[0].status").value("INCONCLUSIVO"))
                .andExpect(jsonPath("$.metricas[0].valor").value(nullValue()))
                .andExpect(jsonPath("$.metricas[9].status").value("INCONCLUSIVO"));
    }

    private static ResultadoMetricasMvp resultadoDisponivel() {
        var cobertura = new ResultadoMetricasMvp.Cobertura(10, 10, new BigDecimal("100.00000000"), true, "Completa");
        return resultado(cobertura, ResultadoMetricasMvp.Estado.CONCLUSIVO, new BigDecimal("10.00000000"));
    }

    private static ResultadoMetricasMvp resultadoIndisponivel() {
        return resultado(new ResultadoMetricasMvp.Cobertura(0, 0, null, false, "Sem dados"),
                ResultadoMetricasMvp.Estado.INCONCLUSIVO, null);
    }

    private static ResultadoMetricasMvp resultado(ResultadoMetricasMvp.Cobertura cobertura,
                                                   ResultadoMetricasMvp.Estado estado, BigDecimal valor) {
        var metricas = java.util.stream.IntStream.rangeClosed(1, 10)
                .mapToObj(numero -> new ResultadoMetricasMvp.Metrica(String.format("MET-%02d", numero), valor,
                        "UNIDADE", estado, cobertura)).toList();
        return new ResultadoMetricasMvp("1.0-rc5", LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), metricas);
    }
}
