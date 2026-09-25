package espm.qsoftaigovernance.governanca.application;

import java.time.Instant;
import java.util.List;

public record AlertaFinOps(
        String id, String periodo, CategoriaAlertaFinOps categoria,
        SeveridadeAlertaFinOps severidade, StatusAlertaFinOps status,
        String titulo, String causa, List<Evidencia> evidencias,
        String acaoRecomendada, String referenciaOrigem,
        Instant criadoEm, Instant atualizadoEm, Instant resolvidoEm
) {
    public record Evidencia(String chave, String rotulo, String valor, String unidade) {}
}
