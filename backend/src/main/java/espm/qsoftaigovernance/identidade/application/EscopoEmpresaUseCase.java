package espm.qsoftaigovernance.identidade.application;

/** Valida o escopo empresarial da identidade autenticada. */
@FunctionalInterface
public interface EscopoEmpresaUseCase {

    void exigirAcesso(String empresaId);

    default String empresaAdministrada() {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirConsultaCatalogo(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirAdministracaoCatalogo(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirAdministracaoPoliticas(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    default ContextoAlertas exigirAcessoAlertas(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    /**
     * Resolve o escopo de uma consulta agregada de métricas. Um gestor recebe
     * obrigatoriamente o departamento sob sua gerência; administradores não
     * recebem restrição departamental dentro da empresa autorizada.
     */
    default ContextoMetricas exigirConsultaMetricas(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    default ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoSolicitado) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerencia(String empresaId, String departamentoId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerenciaSobreFuncionario(String empresaId, String departamentoId, String funcionarioId) {
        throw new AcessoEmpresaNegadoException();
    }

    record ContextoAlertas(String usuarioId, String departamentoId) { }

    record ContextoMetricas(
            String funcionarioId,
            String departamentoId,
            String departamentoPermitidoId,
            String usuarioIdAuditoria
    ) {
        public ContextoMetricas(String funcionarioId, String departamentoId) {
            this(funcionarioId, departamentoId, departamentoId, null);
        }
    }
}
