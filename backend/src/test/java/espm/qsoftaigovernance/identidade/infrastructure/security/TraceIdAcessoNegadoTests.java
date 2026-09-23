package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.governanca.application.TraceContext;
import espm.qsoftaigovernance.governanca.infrastructure.TraceIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;

class TraceIdAcessoNegadoTests {

    @Test
    void acessoNegadoAntesDoControllerPreservaTraceIdNoHeader() throws Exception {
        var request = new MockHttpServletRequest("PUT", "/api/v1/recurso-protegido");
        request.addHeader(TraceContext.HEADER, "trace-403-001");
        var response = new MockHttpServletResponse();
        var handler = new AcessoNegadoAuditHandler((usuario, empresa, origem) -> { });

        new TraceIdFilter().doFilter(request, response, (requisicao, resposta) ->
                handler.handle(request, response, new AccessDeniedException("detalhe-interno")));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getHeader(TraceContext.HEADER)).isEqualTo("trace-403-001");
        assertThat(response.getContentAsString()).doesNotContain("detalhe-interno", "stackTrace");
    }
}
