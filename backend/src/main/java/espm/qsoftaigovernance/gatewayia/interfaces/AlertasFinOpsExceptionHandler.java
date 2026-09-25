package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.AlertaFinOpsInvalidoException;
import espm.qsoftaigovernance.gatewayia.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = AlertasFinOpsController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AlertasFinOpsExceptionHandler {
    @ExceptionHandler({AlertaFinOpsInvalidoException.class, ConstraintViolationException.class})
    ProblemDetail invalido() {
        return problema(HttpStatus.BAD_REQUEST, "CONSULTA_ALERTA_INVALIDA",
                "Verifique os filtros ou a alteração solicitada.");
    }

    @ExceptionHandler(AlertaFinOpsNaoEncontradoException.class)
    ProblemDetail inexistente() {
        return problema(HttpStatus.NOT_FOUND, "ALERTA_FINOPS_NAO_ENCONTRADO",
                "O alerta não foi encontrado no escopo autorizado.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail negado() {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A operação não é permitida para a identidade autenticada.");
    }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
