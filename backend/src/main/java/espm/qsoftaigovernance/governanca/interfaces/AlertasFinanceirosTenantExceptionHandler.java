package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.governanca.application.AlertaIdInvalidoException;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOpsInvalidaException;
import espm.qsoftaigovernance.governanca.application.CorpoResolucaoAlertaInvalidoException;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static espm.qsoftaigovernance.governanca.interfaces.HttpExceptionHandler.problema;

@RestControllerAdvice(assignableTypes = AlertasFinanceirosTenantController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AlertasFinanceirosTenantExceptionHandler {
    @ExceptionHandler(ConsultaAlertasFinOpsInvalidaException.class)
    ProblemDetail consultaInvalida() {
        return problema(HttpStatus.BAD_REQUEST, "CONSULTA_ALERTAS_INVALIDA",
                "Verifique os filtros, o período e os limites de paginação.");
    }

    @ExceptionHandler(AlertaIdInvalidoException.class)
    ProblemDetail idInvalido() {
        return problema(HttpStatus.BAD_REQUEST, "ALERTA_ID_INVALIDO", "O identificador do alerta é inválido.");
    }

    @ExceptionHandler(AlertaFinOpsNaoEncontradoException.class)
    ProblemDetail naoEncontrado() {
        return problema(HttpStatus.NOT_FOUND, "ALERTA_NAO_ENCONTRADO",
                "Alerta não encontrado no escopo autorizado.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A identidade autenticada não possui acesso a alertas desta empresa.");
    }

    @ExceptionHandler(CorpoResolucaoAlertaInvalidoException.class)
    ProblemDetail corpoNaoSuportado() {
        return problema(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "TIPO_MIDIA_NAO_SUPORTADO",
                "A resolução do alerta não aceita corpo na requisição.");
    }
}
