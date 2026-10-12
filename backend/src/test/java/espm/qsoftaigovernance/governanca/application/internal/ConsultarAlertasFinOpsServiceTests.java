package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOpsInvalidaException;
import espm.qsoftaigovernance.governanca.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.governanca.application.AlertaIdInvalidoException;
import espm.qsoftaigovernance.governanca.application.spi.AlertaFinOpsRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ConsultarAlertasFinOpsServiceTests {

    private AlertaFinOpsRepository repository;
    private ConsultarAlertasFinOpsService service;

    @BeforeEach
    void preparar() {
        repository = mock(AlertaFinOpsRepository.class);
        service = new ConsultarAlertasFinOpsService(
                repository, Clock.fixed(Instant.parse("2026-10-09T12:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void aceitaConsultaSemPeriodoEComPeriodoDeAteVinteQuatroMeses() {
        var semPeriodo = consulta(null, null, 0, 20);
        var comPeriodo = consulta(YearMonth.of(2025, 1), YearMonth.of(2026, 12), 1_000_000, 100);

        assertThatCode(() -> service.listar("empresa", semPeriodo)).doesNotThrowAnyException();
        assertThatCode(() -> service.listar("empresa", comPeriodo)).doesNotThrowAnyException();
        verify(repository).listar("empresa", semPeriodo);
        verify(repository).listar("empresa", comPeriodo);
    }

    @Test
    void rejeitaEmpresaConsultaPaginacaoEFiltrosInvalidos() {
        assertInvalid(null, consulta(null, null, 0, 20));
        assertInvalid(" ", consulta(null, null, 0, 20));
        assertInvalid("empresa", null);
        assertInvalid("empresa", consulta(null, null, -1, 20));
        assertInvalid("empresa", consulta(null, null, 1_000_001, 20));
        assertInvalid("empresa", consulta(null, null, 0, 0));
        assertInvalid("empresa", consulta(null, null, 0, 101));
        assertInvalid("empresa", new ConsultaAlertasFinOps(null, null, Set.of(), null, null, 0, 20));
        assertInvalid("empresa", new ConsultaAlertasFinOps(null, Set.of(), null, null, null, 0, 20));
    }

    @Test
    void rejeitaPeriodoParcialInvertidoOuSuperiorAVinteQuatroMeses() {
        assertInvalid("empresa", consulta(YearMonth.of(2026, 1), null, 0, 20));
        assertInvalid("empresa", consulta(null, YearMonth.of(2026, 1), 0, 20));
        assertInvalid("empresa", consulta(YearMonth.of(2026, 2), YearMonth.of(2026, 1), 0, 20));
        assertInvalid("empresa", consulta(YearMonth.of(2024, 1), YearMonth.of(2026, 1), 0, 20));
    }

    @Test
    void detalhamentoValidaEmpresaPresencaEFormatoDoAlerta() {
        assertThatThrownBy(() -> service.detalhar(null, "00000000-0000-0000-0000-000000000001"))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> service.detalhar(" ", "00000000-0000-0000-0000-000000000001"))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> service.detalhar("empresa", null))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
        assertThatThrownBy(() -> service.detalhar("empresa", "nao-e-uuid"))
                .isInstanceOf(AlertaIdInvalidoException.class);
        assertThatThrownBy(() -> service.detalhar(
                "empresa", "00000000-0000-0000-0000-000000000001"
        )).isInstanceOf(AlertaFinOpsNaoEncontradoException.class);
    }

    private ConsultaAlertasFinOps consulta(YearMonth inicio, YearMonth fim, int pagina, int tamanho) {
        return new ConsultaAlertasFinOps(null, Set.of(), Set.of(), inicio, fim, pagina, tamanho);
    }

    private void assertInvalid(String empresaId, ConsultaAlertasFinOps consulta) {
        assertThatThrownBy(() -> service.listar(empresaId, consulta))
                .isInstanceOf(ConsultaAlertasFinOpsInvalidaException.class);
    }
}
