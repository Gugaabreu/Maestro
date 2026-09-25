package espm.qsoftaigovernance.governanca.application;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.function.Supplier;

public final class TraceContext {

    public static final String HEADER = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";
    public static final String MODULE_MDC_KEY = "module";

    private TraceContext() {
    }

    public static Optional<String> atual() {
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }

    public static <T> T noModulo(String modulo, Supplier<T> operacao) {
        var anterior = MDC.get(MODULE_MDC_KEY);
        MDC.put(MODULE_MDC_KEY, modulo);
        try {
            return operacao.get();
        } finally {
            if (anterior == null) {
                MDC.remove(MODULE_MDC_KEY);
            } else {
                MDC.put(MODULE_MDC_KEY, anterior);
            }
        }
    }
}
