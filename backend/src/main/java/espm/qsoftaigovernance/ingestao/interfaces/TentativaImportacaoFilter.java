package espm.qsoftaigovernance.ingestao.interfaces;

import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Inicia a auditoria antes do parsing multipart, que pode falhar antes do controller. */
@Component
public class TentativaImportacaoFilter extends OncePerRequestFilter {

    public static final String ATRIBUTO_ID = TentativaImportacaoFilter.class.getName() + ".tentativaId";

    private final HistoricoImportacaoUseCase historico;

    public TentativaImportacaoFilter(HistoricoImportacaoUseCase historico) {
        this.historico = historico;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta,
                                    FilterChain cadeia) throws ServletException, IOException {
        if (!"POST".equals(requisicao.getMethod())
                || !requisicao.getRequestURI().substring(requisicao.getContextPath().length())
                        .equals("/api/v1/importacoes")) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacao instanceof JwtAuthenticationToken token)) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }
        var empresaId = token.getToken().getClaimAsString("company_id");
        if (empresaId == null || empresaId.isBlank()) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }
        var nomeDeclarado = requisicao.getHeader("X-Import-Source-Name");
        var tentativaId = historico.iniciar(empresaId, token.getToken().getSubject(),
                nomeDeclarado == null || nomeDeclarado.isBlank() ? "[não lido]" : nomeDeclarado);
        historico.acompanhar(tentativaId);
        requisicao.setAttribute(ATRIBUTO_ID, tentativaId);
        resposta.setHeader("X-Import-Attempt-Id", tentativaId);
        try {
            cadeia.doFilter(requisicao, resposta);
        } catch (ServletException | IOException | RuntimeException exception) {
            historico.falhar(tentativaId, "ERRO_INTERNO");
            throw exception;
        } finally {
            historico.pararAcompanhamento(tentativaId);
            if (resposta.getStatus() >= 400) {
                var codigo = switch (resposta.getStatus()) {
                    case 400 -> "REQUISICAO_INVALIDA";
                    case 413 -> "ARQUIVO_MUITO_GRANDE";
                    default -> "HTTP_" + resposta.getStatus();
                };
                historico.falhar(tentativaId, codigo);
            }
        }
    }

}
