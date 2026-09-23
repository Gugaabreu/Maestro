package espm.qsoftaigovernance.governanca.infrastructure;

import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class TraceIdFilterTests {

    private final TraceIdFilter filtro = new TraceIdFilter();

    @Test
    void devePreservarTraceIdValidoNaRespostaENoFluxoInterno() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/recurso");
        request.addHeader(TraceContext.HEADER, "trace-e2e-123");
        var response = new MockHttpServletResponse();
        var observado = new String[1];
        var moduloObservado = new String[1];

        filtro.doFilter(request, response, (requisicao, resposta) -> {
            observado[0] = MDC.get(TraceContext.MDC_KEY);
            moduloObservado[0] = MDC.get("module");
        });

        assertThat(observado[0]).isEqualTo("trace-e2e-123");
        assertThat(moduloObservado[0]).isEqualTo("http");
        assertThat(response.getHeader(TraceContext.HEADER)).isEqualTo("trace-e2e-123");
        assertThat(MDC.get(TraceContext.MDC_KEY)).isNull();
    }

    @Test
    void deveGerarUuidQuandoTraceIdEstiverAusenteOuForInvalido() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/recurso");
        request.addHeader(TraceContext.HEADER, "valor com espaços\nindevido");
        var response = new MockHttpServletResponse();

        filtro.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(TraceContext.HEADER))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
}
