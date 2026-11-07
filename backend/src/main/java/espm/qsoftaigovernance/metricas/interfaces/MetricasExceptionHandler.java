package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.SelecaoFuncionarioNaoPermitidaException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = {MetricasController.class, OrcamentoExecutadoController.class,
        TokensForaPoliticaController.class, AdocaoDepartamentosController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MetricasExceptionHandler {

    @ExceptionHandler({ConsultaMetricasSegurancaInvalidaException.class, ConstraintViolationException.class})
    ProblemDetail consultaInvalida() {
        return problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA",
                "Verifique período e filtros da consulta de métricas.");
    }

    @ExceptionHandler({AcessoEmpresaNegadoException.class, SelecaoFuncionarioNaoPermitidaException.class})
    ProblemDetail acessoNegado() {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A consulta de métricas não é permitida para a identidade autenticada.");
    }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
