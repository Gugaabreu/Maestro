package espm.qsoftaigovernance.governanca.infrastructure;

import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@ActiveProfiles("test")
class StructuredLoggingOutputTests {

    @Test
    void consoleSerializaTimestampNivelModuloETraceIdComoJson(CapturedOutput output) {
        var marcador = "structured-log-contract-001";
        MDC.put(TraceContext.MDC_KEY, marcador);
        MDC.put(TraceContext.MODULE_MDC_KEY, "test-observability");
        try {
            LoggerFactory.getLogger(StructuredLoggingOutputTests.class)
                    .atInfo()
                    .addKeyValue("event", marcador)
                    .log("Evento de contrato do logging estruturado");
        } finally {
            MDC.clear();
        }

        var linha = output.getOut().lines()
                .filter(valor -> valor.contains(marcador))
                .reduce((anterior, atual) -> atual)
                .orElseThrow();
        assertThat(linha)
                .startsWith("{")
                .contains("\"@timestamp\"")
                .contains("\"level\":\"INFO\"")
                .contains("\"module\":\"test-observability\"")
                .contains("\"traceId\":\"" + marcador + "\"")
                .contains("\"event\":\"" + marcador + "\"");
    }
}
