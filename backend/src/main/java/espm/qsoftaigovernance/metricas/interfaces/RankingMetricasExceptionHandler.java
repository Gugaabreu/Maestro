package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = RankingMetricasController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RankingMetricasExceptionHandler {
    @ExceptionHandler({RankingInvalidoException.class, ConstraintViolationException.class})
    ProblemDetail rankingInvalido() { return problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA", "Verifique período, filtros e pesos do ranking."); }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() { return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "A consulta de ranking não é permitida para a identidade autenticada."); }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
