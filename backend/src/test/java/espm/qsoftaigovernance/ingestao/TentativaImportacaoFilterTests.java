package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.interfaces.TentativaImportacaoFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TentativaImportacaoFilterTests {

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void liberaGaugeMesmoQuandoFinalizacaoDoHistoricoFalha() {
        var historico = mock(HistoricoImportacaoUseCase.class);
        when(historico.iniciar("EMPRESA", "USUARIO", "arquivo.csv")).thenReturn("TENTATIVA");
        doThrow(new IllegalStateException("histórico indisponível"))
                .when(historico).pararAcompanhamento("TENTATIVA");
        var registry = new SimpleMeterRegistry();
        var filtro = new TentativaImportacaoFilter(historico, new MetricasOperacionais(registry));
        var jwt = new Jwt("token-controlado", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "none"), Map.of("sub", "USUARIO", "company_id", "EMPRESA"));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        var requisicao = new MockHttpServletRequest("POST", "/api/v1/importacoes");
        requisicao.addHeader("X-Import-Source-Name", "arquivo.csv");
        var resposta = new MockHttpServletResponse();

        assertThatThrownBy(() -> filtro.doFilter(requisicao, resposta, (req, res) -> { }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("histórico indisponível");
        assertThat(registry.get("qsoft.importacoes.ativas").gauge().value()).isZero();
        assertThat(registry.get("qsoft.importacoes.tentativas").tag("resultado", "error")
                .counter().count()).isEqualTo(1);
    }

    @Test
    void ignoraRequisicoesForaDoEndpointEContextosSemTenant() throws Exception {
        var historico = mock(HistoricoImportacaoUseCase.class);
        var filtro = new TentativaImportacaoFilter(
                historico, new MetricasOperacionais(new SimpleMeterRegistry())
        );
        var resposta = new MockHttpServletResponse();

        filtro.doFilter(new MockHttpServletRequest("GET", "/api/v1/importacoes"), resposta, (req, res) -> { });
        filtro.doFilter(new MockHttpServletRequest("POST", "/api/v1/outro"), resposta, (req, res) -> { });
        filtro.doFilter(new MockHttpServletRequest("POST", "/api/v1/importacoes"), resposta, (req, res) -> { });
        autenticar(null);
        filtro.doFilter(new MockHttpServletRequest("POST", "/api/v1/importacoes"), resposta, (req, res) -> { });
        autenticar(" ");
        filtro.doFilter(new MockHttpServletRequest("POST", "/api/v1/importacoes"), resposta, (req, res) -> { });
        verify(historico, never()).iniciar(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void registraNomePadraoEFalhasHttpConhecidasEDesconhecidas() throws Exception {
        var historico = mock(HistoricoImportacaoUseCase.class);
        when(historico.iniciar("EMPRESA", "USUARIO", "[não lido]")).thenReturn("T1", "T2", "T3");
        var filtro = new TentativaImportacaoFilter(
                historico, new MetricasOperacionais(new SimpleMeterRegistry())
        );
        autenticar("EMPRESA");
        executarComStatus(filtro, 400);
        executarComStatus(filtro, 413);
        executarComStatus(filtro, 503);

        verify(historico).falhar("T1", "REQUISICAO_INVALIDA");
        verify(historico).falhar("T2", "ARQUIVO_MUITO_GRANDE");
        verify(historico).falhar("T3", "HTTP_503");
    }

    @Test
    void registraExcecaoDaCadeiaEPropagaFalha() {
        var historico = mock(HistoricoImportacaoUseCase.class);
        when(historico.iniciar("EMPRESA", "USUARIO", "arquivo.csv")).thenReturn("TENTATIVA");
        var filtro = new TentativaImportacaoFilter(
                historico, new MetricasOperacionais(new SimpleMeterRegistry())
        );
        autenticar("EMPRESA");
        var requisicao = new MockHttpServletRequest("POST", "/api/v1/importacoes");
        requisicao.addHeader("X-Import-Source-Name", "arquivo.csv");

        assertThatThrownBy(() -> filtro.doFilter(requisicao, new MockHttpServletResponse(),
                (req, res) -> { throw new java.io.IOException("falha"); }))
                .isInstanceOf(java.io.IOException.class);
        verify(historico).falhar("TENTATIVA", "ERRO_INTERNO");
    }

    private static void executarComStatus(TentativaImportacaoFilter filtro, int status) throws Exception {
        var requisicao = new MockHttpServletRequest("POST", "/api/v1/importacoes");
        var resposta = new MockHttpServletResponse();
        filtro.doFilter(requisicao, resposta, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res)
                .setStatus(status));
    }

    private static void autenticar(String empresaId) {
        var claims = new java.util.HashMap<String, Object>();
        claims.put("sub", "USUARIO");
        if (empresaId != null) claims.put("company_id", empresaId);
        var jwt = new Jwt("token-controlado", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "none"), claims);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
