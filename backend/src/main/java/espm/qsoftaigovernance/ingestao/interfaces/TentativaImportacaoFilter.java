package espm.qsoftaigovernance.ingestao.interfaces;

import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais.ResultadoOperacao;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Inicia a auditoria antes do parsing multipart, que pode falhar antes do controller. */
@Component
public class TentativaImportacaoFilter extends OncePerRequestFilter {

    public static final String ATRIBUTO_ID = TentativaImportacaoFilter.class.getName() + ".tentativaId";

    private final HistoricoImportacaoUseCase historico;
    private final MetricasOperacionais metricas;

    @Autowired
    public TentativaImportacaoFilter(HistoricoImportacaoUseCase historico, MetricasOperacionais metricas) {
        this.historico = historico;
        this.metricas = metricas;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta,
                                    FilterChain cadeia) throws ServletException, IOException {
        var contexto = contextoAuditoria(requisicao);
        if (contexto == null) {
            cadeia.doFilter(requisicao, resposta);
            return;
        }
        var tentativaId = iniciarTentativa(contexto);
        historico.acompanhar(tentativaId);
        requisicao.setAttribute(ATRIBUTO_ID, tentativaId);
        resposta.setHeader("X-Import-Attempt-Id", tentativaId);
        metricas.iniciarImportacao();
        executarComAuditoria(requisicao, resposta, cadeia, tentativaId);
    }

    private ContextoAuditoria contextoAuditoria(HttpServletRequest requisicao) {
        if (!ehRequisicaoDeImportacao(requisicao)) return null;
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacao instanceof JwtAuthenticationToken token)) return null;
        var empresaId = token.getToken().getClaimAsString("company_id");
        if (empresaId == null || empresaId.isBlank()) return null;
        return new ContextoAuditoria(
                empresaId, token.getToken().getSubject(), requisicao.getHeader("X-Import-Source-Name")
        );
    }

    private static boolean ehRequisicaoDeImportacao(HttpServletRequest requisicao) {
        if (!"POST".equals(requisicao.getMethod())) return false;
        var caminho = requisicao.getRequestURI().substring(requisicao.getContextPath().length());
        return caminho.equals("/api/v1/importacoes");
    }

    private String iniciarTentativa(ContextoAuditoria contexto) {
        var nome = contexto.nomeDeclarado();
        var nomeSeguro = nome == null || nome.isBlank() ? "[não lido]" : nome;
        return historico.iniciar(contexto.empresaId(), contexto.usuarioId(), nomeSeguro);
    }

    private void executarComAuditoria(
            HttpServletRequest requisicao, HttpServletResponse resposta,
            FilterChain cadeia, String tentativaId
    ) throws ServletException, IOException {
        var falhouComExcecao = false;
        try {
            cadeia.doFilter(requisicao, resposta);
        } catch (ServletException | IOException | RuntimeException exception) {
            falhouComExcecao = true;
            historico.falhar(tentativaId, "ERRO_INTERNO");
            throw exception;
        } finally {
            finalizarTentativa(tentativaId, resposta, falhouComExcecao);
        }
    }

    private void finalizarTentativa(String tentativaId, HttpServletResponse resposta, boolean falhouComExcecao) {
        var resultado = !falhouComExcecao && resposta.getStatus() < 400
                ? ResultadoOperacao.SUCCESS : ResultadoOperacao.ERROR;
        try {
            historico.pararAcompanhamento(tentativaId);
            registrarFalhaHttp(tentativaId, resposta.getStatus());
        } catch (RuntimeException exception) {
            resultado = ResultadoOperacao.ERROR;
            throw exception;
        } finally {
            metricas.concluirImportacao(resultado);
        }
    }

    private void registrarFalhaHttp(String tentativaId, int status) {
        if (status < 400) return;
        var codigo = switch (status) {
            case 400 -> "REQUISICAO_INVALIDA";
            case 413 -> "ARQUIVO_MUITO_GRANDE";
            default -> "HTTP_" + status;
        };
        historico.falhar(tentativaId, codigo);
    }

    private record ContextoAuditoria(String empresaId, String usuarioId, String nomeDeclarado) {
    }
}
