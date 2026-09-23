package espm.qsoftaigovernance.governanca.interfaces;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.Comparator;

/** Tratamento HTTP geral, sem códigos ou regras de um caso de uso específico. */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class HttpExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(HttpExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public ProblemDetail falhaInesperada(Exception exception) {
        LOGGER.error("Falha interna no processamento HTTP; tipo={}", exception.getClass().getSimpleName());
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "ERRO_INTERNO",
                "Não foi possível concluir a operação.");
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        var erro = status.is5xxServerError()
                ? problema(status, "ERRO_INTERNO", "Não foi possível concluir a operação.")
                : problema(status, "REQUISICAO_INVALIDA",
                        "Verifique o formato JSON, os campos obrigatórios, o método e o tipo de conteúdo da requisição.");
        if (status.is5xxServerError()) {
            LOGGER.error("Falha interna no processamento HTTP; tipo={}", exception.getClass().getSimpleName());
        }
        return super.handleExceptionInternal(exception, erro, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        var erro = problema(status, "REQUISICAO_INVALIDA", "Verifique os campos indicados em erros.");
        var campos = exception.getBindingResult().getFieldErrors().stream()
                .map(campo -> new ErroCampo(campo.getField(),
                        "NotNull".equals(campo.getCode()) || "NotBlank".equals(campo.getCode())
                                ? "Campo obrigatório; não pode ser nulo ou vazio."
                                : "Valor inválido para este campo."))
                .distinct()
                .sorted(Comparator.comparing(ErroCampo::campo).thenComparing(ErroCampo::mensagem))
                .toList();
        erro.setProperty("erros", campos);
        // Não reutiliza mensagens arbitrárias nem valores rejeitados do validador.
        return super.handleExceptionInternal(exception, erro, headers, status, request);
    }

    static ProblemDetail problema(HttpStatusCode status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }

    public record ErroCampo(String campo, String mensagem) {
    }
}
