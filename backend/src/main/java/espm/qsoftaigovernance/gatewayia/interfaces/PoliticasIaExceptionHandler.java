package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.PoliticaInvalidaException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaNaoEncontradaException;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = PoliticasIaController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PoliticasIaExceptionHandler {
    @ExceptionHandler(PoliticaInvalidaException.class)
    ProblemDetail invalida() { return problema(HttpStatus.BAD_REQUEST, "POLITICA_INVALIDA", "Verifique os dados da política."); }

    @ExceptionHandler(PoliticaNaoEncontradaException.class)
    ProblemDetail inexistente() { return problema(HttpStatus.NOT_FOUND, "POLITICA_NAO_ENCONTRADA", "A política não foi encontrada."); }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail negado() { return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "A operação não é permitida para a identidade autenticada."); }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
