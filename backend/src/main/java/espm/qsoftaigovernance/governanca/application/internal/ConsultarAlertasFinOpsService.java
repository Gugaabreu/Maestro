package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.governanca.application.AlertaIdInvalidoException;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOpsInvalidaException;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.spi.AlertaFinOpsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

@Service
public class ConsultarAlertasFinOpsService implements ConsultarAlertasFinOpsUseCase {
    private final AlertaFinOpsRepository alertas;
    private final Clock clock;

    public ConsultarAlertasFinOpsService(AlertaFinOpsRepository alertas, Clock clock) {
        this.alertas = alertas;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public PaginaAlertasFinOps listar(String empresaId, ConsultaAlertasFinOps consulta) {
        validar(empresaId, consulta);
        return alertas.listar(empresaId, consulta);
    }

    @Override
    @Transactional(readOnly = true)
    public AlertaFinOps detalhar(String empresaId, String alertaId) {
        validarId(empresaId, alertaId);
        return alertas.consultar(empresaId, alertaId).orElseThrow(AlertaFinOpsNaoEncontradoException::new);
    }

    @Override
    @Transactional
    public AlertaFinOps resolver(String empresaId, String alertaId) {
        validarId(empresaId, alertaId);
        return alertas.resolver(empresaId, alertaId, clock.instant())
                .orElseThrow(AlertaFinOpsNaoEncontradoException::new);
    }

    private static void validar(String empresaId, ConsultaAlertasFinOps consulta) {
        validarEmpresa(empresaId);
        if (consulta == null) throw new ConsultaAlertasFinOpsInvalidaException();
        validarPaginacao(consulta);
        validarFiltros(consulta);
        validarPeriodo(consulta);
    }

    private static void validarEmpresa(String empresaId) {
        if (empresaId == null || empresaId.isBlank()) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
    }

    private static void validarPaginacao(ConsultaAlertasFinOps consulta) {
        if (consulta.pagina() < 0 || consulta.pagina() > 1_000_000) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
        if (consulta.tamanho() < 1 || consulta.tamanho() > 100) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
    }

    private static void validarFiltros(ConsultaAlertasFinOps consulta) {
        if (consulta.categorias() == null || consulta.severidades() == null) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
    }

    private static void validarPeriodo(ConsultaAlertasFinOps consulta) {
        var inicio = consulta.periodoInicio();
        var fim = consulta.periodoFim();
        if ((inicio == null) != (fim == null)) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
        if (inicio != null && inicio.isAfter(fim)) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
        if (inicio != null && ChronoUnit.MONTHS.between(inicio, fim) + 1 > 24) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
    }

    private static void validarId(String empresaId, String alertaId) {
        if (empresaId == null || empresaId.isBlank() || alertaId == null) {
            throw new ConsultaAlertasFinOpsInvalidaException();
        }
        try {
            java.util.UUID.fromString(alertaId);
        } catch (IllegalArgumentException exception) {
            throw new AlertaIdInvalidoException();
        }
    }
}
