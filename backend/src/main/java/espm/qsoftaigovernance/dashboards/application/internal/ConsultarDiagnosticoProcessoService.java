package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("homologacao")
public class ConsultarDiagnosticoProcessoService implements ConsultarDiagnosticoProcessoUseCase {
    private final EscopoEmpresaUseCase escopo;
    private final BaseProcessosSinteticos base;

    public ConsultarDiagnosticoProcessoService(EscopoEmpresaUseCase escopo, BaseProcessosSinteticos base) {
        this.escopo = escopo;
        this.base = base;
    }

    @Override
    public Resultado consultar(String empresa, String processo) {
        var contexto = escopo.exigirConsultaMetricas(empresa);
        if (contexto.funcionarioId() != null || contexto.departamentoPermitidoId() != null
                || contexto.usuarioIdAuditoria() != null) throw new AcessoEmpresaNegadoException();

        if (!base.empresaDeDemonstracao(empresa)) return indisponivel(empresa, processo);
        var metadados = base.metadados();
        var fonte = new Fonte(metadados.fonte(), metadados.versao(), metadados.sha256Eventos(),
                AnalisarProcessoSintetico.VERSAO, metadados.minimoCasos());
        return base.consultar(empresa, processo).map(item -> AnalisarProcessoSintetico.analisar(item, fonte))
                .orElseGet(() -> indisponivel(empresa, processo));
    }

    private static Resultado indisponivel(String empresa, String processo) {
        return new Resultado(empresa, processo, null, Estado.INDISPONIVEL, null, null, null);
    }
}
