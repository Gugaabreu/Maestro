package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.*;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = CatalogoModelosController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CatalogoModelosExceptionHandler {
    @ExceptionHandler(CatalogoInvalidoException.class)
    ProblemDetail invalido() { return problema(HttpStatus.BAD_REQUEST, "CATALOGO_INVALIDO", "Verifique os dados do catálogo."); }

    @ExceptionHandler(ModeloCatalogoDuplicadoException.class)
    ProblemDetail duplicado() { return problema(HttpStatus.CONFLICT, "MODELO_DUPLICADO", "O modelo já pertence ao catálogo da empresa."); }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail negado() { return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "A operação não é permitida para a identidade autenticada."); }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
