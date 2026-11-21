package espm.qsoftaigovernance.gatewayia.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlertasFinOpsUseCase {

    Pagina listar(String empresaId, String departamentoId, Filtro filtro);

    Optional<Alerta> consultar(String empresaId, String departamentoId, UUID alertaId);

    boolean existeBloqueioDeRiscoProprio(String empresaId, String usuarioId, Instant inicioInclusivo, Instant fimExclusivo);

    Alerta alterarEstado(String empresaId, String departamentoId, UUID alertaId,
                         String usuarioId, AlteracaoEstado alteracao);

    enum Categoria { MODELO_NAO_AUTORIZADO, LIMITE_TOKENS, LIMITE_CUSTO, RISCO_BLOQUEADO }
    enum Severidade { BAIXA, MEDIA, ALTA, CRITICA }
    enum Status { ABERTO, RECONHECIDO, RESOLVIDO }

    record Filtro(Instant inicio, Instant fim, Categoria categoria, Severidade severidade,
                  Status status, int pagina, int tamanho) { }

    record AlteracaoEstado(Status status, String observacao) { }

    record Alerta(
            UUID id, String empresaId, String departamentoId, String usuarioId, String politicaId,
            Categoria categoria, Severidade severidade, Status status, String evidencia,
            String ferramentaId, String modeloId, Instant ocorridoEm,
            Instant inicioVigencia, Instant fimVigencia,
            Instant reconhecidoEm, String reconhecidoPor,
            Instant resolvidoEm, String resolvidoPor, String observacaoResolucao) { }

    record Pagina(List<Alerta> itens, int pagina, int tamanho, long total, int totalPaginas) { }
}
