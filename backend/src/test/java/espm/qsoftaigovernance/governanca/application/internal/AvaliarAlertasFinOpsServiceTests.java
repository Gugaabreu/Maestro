package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.spi.AlertaFinOpsRepository;
import espm.qsoftaigovernance.governanca.application.spi.DadosAvaliacaoFinOpsRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AvaliarAlertasFinOpsServiceTests {
    private static final String EMPRESA = "COMP-1";
    private static final LocalDate HOJE = LocalDate.of(2026, 9, 10);

    @Test
    void aplicaLimitesExatosDeOrcamentoELicenca() {
        var dados = mock(DadosAvaliacaoFinOpsRepository.class);
        var alertas = mock(AlertaFinOpsRepository.class);
        var periodo = YearMonth.from(HOJE);
        when(dados.listarOrcamentos(EMPRESA, periodo)).thenReturn(List.of(
                orcamento(1, "69"), orcamento(2, "70"), orcamento(3, "89"), orcamento(4, "90")
        ));
        when(dados.listarLicencasComVencimentoAte(EMPRESA, HOJE.plusDays(30))).thenReturn(List.of(
                licenca(1, 30), licenca(2, 6), licenca(3, 5), licenca(4, 0), licenca(5, -2)
        ));
        when(dados.listarProvedoresEsperados(anyString(), any())).thenReturn(List.of());

        servico(dados, alertas, HOJE).avaliarEmpresa(EMPRESA);

        var captor = ArgumentCaptor.forClass(AlertaFinOpsRepository.Condicao.class);
        verify(alertas, org.mockito.Mockito.times(8)).registrar(captor.capture(), any());
        var orcamentos = captor.getAllValues().stream()
                .filter(item -> item.categoria() == CategoriaAlertaFinOps.ORCAMENTO).toList();
        assertThat(orcamentos).extracting(AlertaFinOpsRepository.Condicao::referenciaOrigem)
                .noneMatch(valor -> valor.contains("budget:1:"));
        assertThat(orcamentos).extracting(AlertaFinOpsRepository.Condicao::severidade)
                .containsExactly(SeveridadeAlertaFinOps.AVISO, SeveridadeAlertaFinOps.AVISO,
                        SeveridadeAlertaFinOps.CRITICO);
        var licencas = captor.getAllValues().stream()
                .filter(item -> item.categoria() == CategoriaAlertaFinOps.LICENCA).toList();
        assertThat(licencas).extracting(AlertaFinOpsRepository.Condicao::severidade)
                .containsExactly(SeveridadeAlertaFinOps.AVISO, SeveridadeAlertaFinOps.AVISO,
                        SeveridadeAlertaFinOps.CRITICO, SeveridadeAlertaFinOps.CRITICO,
                        SeveridadeAlertaFinOps.CRITICO);
    }

    @Test
    void somenteAvaliaFaturaDepoisDoQuintoDiaUtil() {
        var dadosNoLimite = mock(DadosAvaliacaoFinOpsRepository.class);
        var alertas = mock(AlertaFinOpsRepository.class);
        var quintoDiaUtil = LocalDate.of(2026, 9, 7);
        when(dadosNoLimite.listarOrcamentos(anyString(), any())).thenReturn(List.of());
        when(dadosNoLimite.listarLicencasComVencimentoAte(anyString(), any())).thenReturn(List.of());

        servico(dadosNoLimite, alertas, quintoDiaUtil).avaliarEmpresa(EMPRESA);

        verify(dadosNoLimite, never()).listarProvedoresEsperados(anyString(), any());

        var dadosDepois = mock(DadosAvaliacaoFinOpsRepository.class);
        when(dadosDepois.listarOrcamentos(anyString(), any())).thenReturn(List.of());
        when(dadosDepois.listarLicencasComVencimentoAte(anyString(), any())).thenReturn(List.of());
        when(dadosDepois.listarProvedoresEsperados(EMPRESA, YearMonth.of(2026, 8)))
                .thenReturn(List.of("Fornecedor"));
        when(dadosDepois.possuiFatura(EMPRESA, "Fornecedor", YearMonth.of(2026, 9))).thenReturn(false);

        servico(dadosDepois, alertas, quintoDiaUtil.plusDays(1)).avaliarEmpresa(EMPRESA);

        var captor = ArgumentCaptor.forClass(AlertaFinOpsRepository.Condicao.class);
        verify(alertas).registrar(captor.capture(), any());
        assertThat(captor.getValue().categoria()).isEqualTo(CategoriaAlertaFinOps.FATURA_AUSENTE);
        assertThat(captor.getValue().severidade()).isEqualTo(SeveridadeAlertaFinOps.AVISO);
    }

    private static AvaliarAlertasFinOpsService servico(
            DadosAvaliacaoFinOpsRepository dados, AlertaFinOpsRepository alertas, LocalDate data
    ) {
        var clock = Clock.fixed(data.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        return new AvaliarAlertasFinOpsService(dados, alertas, clock);
    }

    private static DadosAvaliacaoFinOpsRepository.Orcamento orcamento(long id, String consumido) {
        return new DadosAvaliacaoFinOpsRepository.Orcamento(
                id, "CC-" + id, new BigDecimal("100"), new BigDecimal(consumido));
    }

    private static DadosAvaliacaoFinOpsRepository.Licenca licenca(long id, int dias) {
        return new DadosAvaliacaoFinOpsRepository.Licenca(
                id, "TOOL-" + id, "Ferramenta " + id, HOJE.plusDays(dias));
    }
}
