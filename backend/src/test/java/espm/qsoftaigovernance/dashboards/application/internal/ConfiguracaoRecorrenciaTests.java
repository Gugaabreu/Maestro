package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConfiguracaoRecorrenciaTests {

    private NamedParameterJdbcTemplate jdbc;
    private EscopoEmpresaUseCase escopo;
    private AuditarConsultaPrivilegiadaUseCase auditoria;
    private ConfiguracaoRecorrencia configuracao;

    @BeforeEach
    void preparar() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        escopo = mock(EscopoEmpresaUseCase.class);
        auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
        configuracao = new ConfiguracaoRecorrencia(jdbc, escopo, auditoria);
        when(escopo.exigirAdministracaoRecorrencia("C01")).thenReturn("admin-01");
    }

    @Test
    void salvaLimiarComPremissasOpcionaisSemBloquearAEmpresaEAudita() {
        var resultado = configuracao.salvar("C01", 10, null, null);

        assertThat(resultado.minimoChamadas()).isEqualTo(10);
        assertThat(resultado.configurado()).isTrue();
        verify(jdbc).update(anyString(), any(org.springframework.jdbc.core.namedparam.MapSqlParameterSource.class));
        verify(jdbc, never()).queryForObject(anyString(), any(org.springframework.jdbc.core.namedparam.MapSqlParameterSource.class),
                org.mockito.ArgumentMatchers.eq(String.class));
        verify(auditoria).registrarPermitido("admin-01", "C01", "ranking-recurrence-settings-update");
    }

    @Test
    void rejeitaLimiarAbaixoDoMinimo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 0, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaLimiarAcimaDoMaximo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 100_001, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaCustoNegativo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 10, new BigDecimal("-0.01"), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaCustoAcimaDoMaximo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 10, new BigDecimal("1000000.01"), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaReducaoAbaixoDoMinimo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 10, null, new BigDecimal("0.009")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaReducaoAcimaDoMaximo() {
        assertThatThrownBy(() -> configuracao.salvar("C01", 10, null, new BigDecimal("100.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
