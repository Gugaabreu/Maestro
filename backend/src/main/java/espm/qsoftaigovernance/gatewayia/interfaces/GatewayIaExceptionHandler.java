package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaVioladaException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayIaExceptionHandler {

    @ExceptionHandler(ModeloCatalogoNaoEncontradoException.class)
    ProblemDetail inexistente() {
        return problema(HttpStatus.NOT_FOUND, "MODELO_NAO_ENCONTRADO",
                "O modelo não existe no catálogo da empresa.");
    }

    @ExceptionHandler(ModeloNaoAutorizadoException.class)
    ProblemDetail bloqueado() {
        return problema(HttpStatus.FORBIDDEN, "MODELO_NAO_AUTORIZADO",
                "O modelo não está autorizado para a empresa.");
    }

    @ExceptionHandler(PoliticaVioladaException.class)
    ProblemDetail politicaViolada(PoliticaVioladaException exception) {
        var problema = problema(HttpStatus.FORBIDDEN, "POLITICA_DE_IA_VIOLADA",
                "A chamada foi bloqueada por uma política ativa de governança.");
        problema.setProperty("politicaId", exception.politicaId());
        problema.setProperty("categoria", exception.categoria());
        return problema;
    }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
