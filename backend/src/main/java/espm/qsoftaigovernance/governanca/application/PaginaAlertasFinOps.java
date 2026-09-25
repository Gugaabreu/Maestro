package espm.qsoftaigovernance.governanca.application;

import java.util.List;

public record PaginaAlertasFinOps(
        List<AlertaFinOps> itens, int pagina, int tamanho, long totalElementos,
        int totalPaginas, TotaisPorStatus totaisPorStatus
) {
    public record TotaisPorStatus(long ativos, long resolvidos) {}
}
