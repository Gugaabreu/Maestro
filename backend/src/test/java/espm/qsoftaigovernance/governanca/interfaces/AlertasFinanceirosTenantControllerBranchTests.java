package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOpsInvalidaException;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.StatusAlertaFinOps;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AlertasFinanceirosTenantControllerBranchTests {

    private ConsultarAlertasFinOpsUseCase alertas;
    private AlertasFinanceirosTenantController controller;

    @BeforeEach
    void preparar() {
        alertas = mock(ConsultarAlertasFinOpsUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.empresaAdministrada()).thenReturn("empresa-a");
        when(alertas.listar(any(), any())).thenReturn(
                new PaginaAlertasFinOps(List.of(), 0, 20, 0, 0,
                        new PaginaAlertasFinOps.TotaisPorStatus(0, 0))
        );
        controller = new AlertasFinanceirosTenantController(alertas, escopo);
    }

    @Test
    void converteTodosOsFiltrosValidosSemPerderOrdemOuPeriodo() {
        var resposta = controller.listar(
                "ATIVO", "ORCAMENTO,LICENCA,FATURA_AUSENTE", "AVISO,CRITICO",
                "2026-01", "2026-12", 2, 50
        );

        var captor = ArgumentCaptor.forClass(ConsultaAlertasFinOps.class);
        verify(alertas).listar(org.mockito.ArgumentMatchers.eq("empresa-a"), captor.capture());
        var consulta = captor.getValue();
        assertThat(consulta.status()).isEqualTo(StatusAlertaFinOps.ATIVO);
        assertThat(consulta.categorias()).containsExactlyInAnyOrderElementsOf(Set.of(
                CategoriaAlertaFinOps.ORCAMENTO,
                CategoriaAlertaFinOps.LICENCA,
                CategoriaAlertaFinOps.FATURA_AUSENTE
        ));
        assertThat(consulta.severidades()).containsExactlyInAnyOrder(
                SeveridadeAlertaFinOps.AVISO, SeveridadeAlertaFinOps.CRITICO
        );
        assertThat(consulta.periodoInicio()).isEqualTo(YearMonth.of(2026, 1));
        assertThat(consulta.periodoFim()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(resposta.getHeaders().getCacheControl()).contains("no-store");
    }

    @Test
    void aceitaFiltrosOpcionaisAusentes() {
        controller.listar(null, null, null, null, null, 0, 20);

        var captor = ArgumentCaptor.forClass(ConsultaAlertasFinOps.class);
        verify(alertas).listar(org.mockito.ArgumentMatchers.eq("empresa-a"), captor.capture());
        assertThat(captor.getValue().status()).isNull();
        assertThat(captor.getValue().categorias()).isEmpty();
        assertThat(captor.getValue().severidades()).isEmpty();
    }

    @Test
    void rejeitaStatusPeriodoCategoriasESeveridadesInvalidos() {
        assertThatThrownBy(() -> controller.listar("INVALIDO", null, null, null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, null, null, "2026-13", null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, " ", null, null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, "ORCAMENTO,", null, null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, "ORCAMENTO,ORCAMENTO", null, null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, "DESCONHECIDA", null, null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> controller.listar(null, null, "AVISO,", null, null, 0, 20))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
    }
}
