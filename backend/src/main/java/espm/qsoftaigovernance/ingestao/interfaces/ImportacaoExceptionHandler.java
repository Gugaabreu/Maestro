package espm.qsoftaigovernance.ingestao.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.net.URI;

/** Traduz falhas de importação sem devolver conteúdo, SQL ou detalhes internos. */
@RestControllerAdvice(assignableTypes = ImportacaoController.class)
@Order(0)
public class ImportacaoExceptionHandler {

    @ExceptionHandler(ImportacaoException.class)
    public ProblemDetail importacao(ImportacaoException exception) {
        return switch (exception.tipo()) {
            case REQUISICAO_INVALIDA -> problema(HttpStatus.BAD_REQUEST,
                    "IMPORTACAO_REQUISICAO_INVALIDA", exception.getMessage());
            case TIPO_ARQUIVO_DESCONHECIDO -> problema(HttpStatus.BAD_REQUEST,
                    "IMPORTACAO_TIPO_DESCONHECIDO", exception.getMessage());
            case ESQUEMA_INVALIDO -> problema(HttpStatus.BAD_REQUEST,
                    "IMPORTACAO_ESQUEMA_INVALIDO", exception.getMessage());
            case ARQUIVO_MUITO_GRANDE -> problema(HttpStatusCode.valueOf(413),
                    "IMPORTACAO_ARQUIVO_MUITO_GRANDE", exception.getMessage());
            case LOTE_NAO_ENCONTRADO -> problema(HttpStatus.NOT_FOUND,
                    "IMPORTACAO_LOTE_NAO_ENCONTRADO", exception.getMessage());
            case LOTE_NAO_CONFIRMAVEL -> problema(HttpStatusCode.valueOf(422),
                    "IMPORTACAO_LOTE_NAO_CONFIRMAVEL", exception.getMessage());
            case LOTE_NAO_CANCELAVEL -> problema(HttpStatus.CONFLICT,
                    "IMPORTACAO_LOTE_NAO_CANCELAVEL", exception.getMessage());
            case CONFLITO_DE_REPROCESSAMENTO -> problema(HttpStatus.CONFLICT,
                    "IMPORTACAO_CONFLITO_REPROCESSAMENTO", exception.getMessage());
            case CONFLITO_NA_CONFIRMACAO -> problema(HttpStatus.CONFLICT,
                    "IMPORTACAO_CONFLITO_NA_CONFIRMACAO", exception.getMessage());
        };
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    public ProblemDetail acessoNegado(AcessoEmpresaNegadoException exception) {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_EMPRESA_NEGADO",
                "A empresa solicitada não pertence ao escopo autenticado.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail tamanhoExcedido(MaxUploadSizeExceededException exception) {
        return problema(HttpStatusCode.valueOf(413), "IMPORTACAO_ARQUIVO_MUITO_GRANDE",
                "O arquivo CSV deve possuir no máximo 5 MB.");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail arquivoAusente(MissingServletRequestPartException exception) {
        return problema(HttpStatus.BAD_REQUEST, "IMPORTACAO_REQUISICAO_INVALIDA",
                "O arquivo CSV é obrigatório.");
    }


    private static ProblemDetail problema(HttpStatusCode status, String codigo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setType(URI.create("about:blank"));
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
