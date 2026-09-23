package espm.qsoftaigovernance.governanca.infrastructure;

import espm.qsoftaigovernance.governanca.application.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceIdFilter.class);
    private static final Pattern TRACE_ID_VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        var traceId = resolverTraceId(request.getHeader(TraceContext.HEADER));
        var inicio = System.nanoTime();
        MDC.put(TraceContext.MDC_KEY, traceId);
        MDC.put(TraceContext.MODULE_MDC_KEY, "http");
        response.setHeader(TraceContext.HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            var duracaoMs = (System.nanoTime() - inicio) / 1_000_000;
            LOGGER.atInfo()
                    .addKeyValue("event", "http_request_completed")
                    .addKeyValue("method", request.getMethod())
                    .addKeyValue("path", request.getRequestURI())
                    .addKeyValue("status", response.getStatus())
                    .addKeyValue("durationMs", duracaoMs)
                    .addKeyValue("result", response.getStatus() < 400 ? "success" : "error")
                    .log("Requisição HTTP concluída");
            MDC.remove(TraceContext.MODULE_MDC_KEY);
            MDC.remove(TraceContext.MDC_KEY);
        }
    }

    static String resolverTraceId(String recebido) {
        return recebido != null && TRACE_ID_VALIDO.matcher(recebido).matches()
                ? recebido
                : UUID.randomUUID().toString();
    }
}
