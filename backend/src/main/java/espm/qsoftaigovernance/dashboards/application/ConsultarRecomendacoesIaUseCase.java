package espm.qsoftaigovernance.dashboards.application;

import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Cobertura;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado;
import java.time.LocalDate;
import java.util.List;

public interface ConsultarRecomendacoesIaUseCase {
    Resultado consultar(String empresa, LocalDate periodo, boolean pessoal);

    enum EstadoMl { DISPONIVEL, SEM_ACAO_ELEGIVEL, INDISPONIVEL }
    enum Origem { ML, DETERMINISTICA }

    record Resultado(String empregado, String departamento, EstadoMl estadoMl, Estado estadoFinOps, List<Acao> acoes) { }

    record Evidencia(String chave, String fonte, Object valor, String unidade, String versao, Cobertura cobertura) { }

    record Acao(Origem origem, String regraId, String regraVersao, int prioridade, String profileId,
                String modelVersion, String acao, String justificativa, List<Evidencia> evidencias, String limitacao) {
        public Acao naPrioridade(int ordem) {
            return new Acao(origem, regraId, regraVersao, ordem, profileId, modelVersion,
                    acao, justificativa, evidencias, limitacao);
        }
    }
}
