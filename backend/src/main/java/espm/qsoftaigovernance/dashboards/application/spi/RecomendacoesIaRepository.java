package espm.qsoftaigovernance.dashboards.application.spi;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Grupo;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Acao;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.EstadoMl;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RecomendacoesIaRepository {
    boolean bloquearTenantDemo(String empresa);
    List<Alvo> colaboradores(String empresa, LocalDate periodo);
    List<String> departamentos(String empresa);
    boolean catalogoAprovado(String empresa, String departamento, LocalDate hoje);
    Optional<Snapshot> consultar(String empresa, LocalDate periodo, Escopo escopo, String id);
    int publicar(String empresa, LocalDate periodo, Instant instante, List<Item> itens);

    enum Escopo { PESSOAL, DEPARTAMENTO, EMPRESA }
    record Alvo(String empregado, String departamento) { }
    record Item(Escopo escopo, String id, Snapshot snapshot) { }
    record Snapshot(String departamento, EstadoMl estado, Estado estadoFinOps, List<Grupo> grupos, List<Acao> acoes,
                    List<String> referenciaSemMl) { }
}
