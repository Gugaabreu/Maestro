package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import espm.qsoftaigovernance.governanca.infrastructure.TraceIdFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TraceIdProblemDetailAdviceTests {

    private final TraceIdProblemDetailAdvice advice = new TraceIdProblemDetailAdvice();

    @AfterEach
    void limparContexto() {
        MDC.clear();
    }

    @Test
    void deveAcrescentarTraceIdAoErroSemExporDetalhesInternos() {
        MDC.put(TraceContext.MDC_KEY, "trace-erro-001");
        var problema = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Não foi possível concluir a operação."
        );

        var resposta = (ProblemDetail) advice.beforeBodyWrite(
                problema, null, null, null, null, null);

        assertThat(resposta.getProperties()).containsEntry("traceId", "trace-erro-001");
        assertThat(resposta.getProperties()).doesNotContainKeys("stackTrace", "exception");
    }

    @Test
    void erroHttpRealPreservaTraceIdSemExporStackTrace() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ControllerComFalha())
                .setControllerAdvice(new HttpExceptionHandler(), new TraceIdProblemDetailAdvice())
                .addFilters(new TraceIdFilter())
                .build();

        var resposta = mvc.perform(get("/falha-controlada")
                        .header(TraceContext.HEADER, "trace-erro-http-001"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(TraceContext.HEADER, "trace-erro-http-001"))
                .andExpect(jsonPath("$.traceId").value("trace-erro-http-001"))
                .andReturn().getResponse().getContentAsString();

        assertThat(resposta).doesNotContain("IllegalStateException", "stackTrace", "segredo-interno");
    }

    @RestController
    static class ControllerComFalha {
        @GetMapping("/falha-controlada")
        String falhar() {
            throw new IllegalStateException("segredo-interno");
        }
    }
}
