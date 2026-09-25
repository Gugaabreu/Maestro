package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.AuditarAutorizacaoUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class AcessoNegadoAuditHandler implements AccessDeniedHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(AcessoNegadoAuditHandler.class);
    private final AuditarAutorizacaoUseCase auditoria;

    public AcessoNegadoAuditHandler(AuditarAutorizacaoUseCase auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        if (request.getUserPrincipal() instanceof JwtAuthenticationToken autenticacao) {
            try {
                auditoria.registrarNegado(
                        autenticacao.getToken().getSubject(),
                        autenticacao.getToken().getClaimAsString("company_id"),
                        request.getMethod() + " " + request.getRequestURI()
                );
            } catch (RuntimeException exception) {
                LOGGER.warn("Não foi possível registrar a negativa de autorização; tipo={}",
                        exception.getClass().getSimpleName());
            }
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
    }
}
