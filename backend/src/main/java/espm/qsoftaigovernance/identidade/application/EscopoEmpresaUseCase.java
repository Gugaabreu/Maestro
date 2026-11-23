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

    /** Resolve o colaborador autenticado, inclusive quando o próprio usuário possui papel de gestor. */
    default ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    /** Resolve a titularidade da jornada sem conceder acesso a métricas individuais. */
    default ContextoAprendizado exigirAprendizado(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    /** Ranking só pode ser visto por gestão; colaboradores não recebem lista de colegas. */
    default ContextoMetricas exigirConsultaRanking(String empresaId, String departamentoSolicitado) {
        throw new AcessoEmpresaNegadoException();
    }

    /** Pesos do ranking pertencem exclusivamente ao administrador da empresa. */
    default void exigirAdministracaoRanking(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    /** Configurações que mudam o limiar corporativo pertencem ao administrador do tenant. */
    default String exigirAdministracaoRecorrencia(String empresaId) {
        throw new AcessoEmpresaNegadoException();
    }

    /** Identidade derivada do JWT para avaliar exclusivamente o próprio registro de uso. */
    default ContextoAvaliacaoUtilidade exigirAvaliacaoUtilidade() {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerencia(String empresaId, String departamentoId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerenciaSobreFuncionario(String empresaId, String departamentoId, String funcionarioId) {
        throw new AcessoEmpresaNegadoException();
    }

    record ContextoAlertas(String usuarioId, String departamentoId) { }

    record ContextoAvaliacaoUtilidade(String empresaId, String colaboradorId) { }

    record ContextoUsoPessoal(String funcionarioId, String departamentoId) { }

    record ContextoAprendizado(String funcionarioId, PapelAcesso perfil) { }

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
