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

    default void exigirGerencia(String empresaId, String departamentoId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerenciaSobreFuncionario(String empresaId, String departamentoId, String funcionarioId) {
        throw new AcessoEmpresaNegadoException();
    }

    record ContextoAlertas(String usuarioId, String departamentoId) { }
}
