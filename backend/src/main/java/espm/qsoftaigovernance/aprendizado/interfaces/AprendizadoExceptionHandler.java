package espm.qsoftaigovernance.aprendizado.interfaces;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {
        AprendizadoController.class, GeracaoLicoesController.class, CatalogoEficaciaController.class
})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AprendizadoExceptionHandler {

    @ExceptionHandler(AprendizadoException.class)
    ResponseEntity<ProblemDetail> problema(AprendizadoException erro) {
        return switch (erro.tipo()) {
            case INVALIDO -> entradaInvalida();
            case NAO_ENCONTRADO -> erro(HttpStatus.NOT_FOUND, "RECURSO_NAO_ENCONTRADO",
                    "A lição ou oferta solicitada não está disponível.");
            case SUBMISSAO_NAO_PERMITIDA -> erro(HttpStatus.CONFLICT, "SUBMISSAO_NAO_PERMITIDA",
                    "A ação não é permitida no estado atual da oferta.");
        };
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ProblemDetail> entradaInvalida() {
        return erro(HttpStatus.BAD_REQUEST, "APRENDIZADO_INVALIDO", "Verifique os dados da operação de aprendizado.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ResponseEntity<ProblemDetail> acessoNegado() {
        return erro(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "A operação não é permitida para a identidade autenticada.");
    }

    private static ResponseEntity<ProblemDetail> erro(HttpStatus status, String codigo, String mensagem) {
        var problema = ProblemDetail.forStatusAndDetail(status, mensagem);
        problema.setProperty("codigo", codigo);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(problema);
    }
}
