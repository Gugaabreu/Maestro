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
}
