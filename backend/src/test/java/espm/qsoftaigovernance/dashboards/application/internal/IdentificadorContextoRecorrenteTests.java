package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.interfaces.OportunidadesRecorrenciaController;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IdentificadorContextoRecorrenteTests {

    private static final String CHAVE = "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f";

    @Test
    void produzIdentificadorEstavelSeparadoPorEmpresaVersaoELimitesDosCampos() {
        var identificador = new IdentificadorContextoRecorrente(CHAVE);
        var mac = identificador.iniciar().orElseThrow();
        var id = identificador.identificar(mac, "v1", "A", "bc", "d");

        assertThat(id).matches("[a-f0-9]{64}");
        assertThat(identificador.identificar(mac, "v1", "A", "bc", "d")).isEqualTo(id);
        assertThat(identificador.identificar(mac, "v1", "B", "bc", "d")).isNotEqualTo(id);
        assertThat(identificador.identificar(mac, "v2", "A", "bc", "d")).isNotEqualTo(id);
        assertThat(identificador.identificar(mac, "v1", "A", "b", "cd")).isNotEqualTo(id);
    }

    @Test
    void configuracaoAusenteRetornaIndisponibilidadeSemConsultarHistorico() throws Exception {
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var historico = mock(ConsultarUsoRecorrente.class);
        var configuracao = mock(ConfiguracaoRecorrencia.class);
        when(configuracao.consultar("C01")).thenReturn(new ConfiguracaoRecorrencia.Configuracao(10, null, null, false));
        var consulta = new ConsultarOportunidadesRecorrencia(escopo, historico,
                new IdentificadorContextoRecorrente(""), configuracao, Clock.systemUTC());
        var http = MockMvcBuilders.standaloneSetup(new OportunidadesRecorrenciaController(consulta)).build();

        http.perform(get("/api/v1/empresas/C01/oportunidades-recorrencia"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("ERRO_INTERNO"));
        verifyNoInteractions(historico);
        assertThat(new IdentificadorContextoRecorrente("invalida").iniciar()).isEmpty();
    }
}
