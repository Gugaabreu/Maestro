package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeDuplicadaException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInelegivelException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInvalidaException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeNaoEncontradaException;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static espm.qsoftaigovernance.governanca.interfaces.HttpExceptionHandler.problema;

@RestControllerAdvice(assignableTypes = UtilidadeConsumoIaController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UtilidadeConsumoIaExceptionHandler {
    @ExceptionHandler(AvaliacaoUtilidadeInvalidaException.class)
    ProblemDetail invalida(AvaliacaoUtilidadeInvalidaException exception) {
        return problema(HttpStatus.BAD_REQUEST, "AVALIACAO_INVALIDA", "A nota deve ser um inteiro entre 1 e 5.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail negada(AcessoEmpresaNegadoException exception) {
        return problema(HttpStatus.FORBIDDEN, "AVALIACAO_NAO_PERMITIDA",
                "O perfil autenticado não possui permissão para avaliar este uso.");
    }

    @ExceptionHandler(AvaliacaoUtilidadeNaoEncontradaException.class)
    ProblemDetail naoEncontrada(AvaliacaoUtilidadeNaoEncontradaException exception) {
        return problema(HttpStatus.NOT_FOUND, "USO_NAO_ENCONTRADO",
                "Registro de uso não encontrado no escopo autenticado.");
    }

    @ExceptionHandler(AvaliacaoUtilidadeDuplicadaException.class)
    ProblemDetail duplicada(AvaliacaoUtilidadeDuplicadaException exception) {
        return problema(HttpStatus.CONFLICT, "AVALIACAO_JA_REGISTRADA",
                "Este registro de uso já possui avaliação e não pode ser alterado.");
    }

    @ExceptionHandler(AvaliacaoUtilidadeInelegivelException.class)
    ProblemDetail inelegivel(AvaliacaoUtilidadeInelegivelException exception) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "USO_INELEGIVEL",
                "Somente usos tecnicamente bem-sucedidos e com requisições podem ser avaliados.");
    }
}
