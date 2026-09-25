package espm.qsoftaigovernance.identidade.application;

/** Valida o escopo empresarial da identidade autenticada. */
@FunctionalInterface
public interface EscopoEmpresaUseCase {

    void exigirAcesso(String empresaId);

    default String empresaAdministrada() {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerencia(String empresaId, String departamentoId) {
        throw new AcessoEmpresaNegadoException();
    }

    default void exigirGerenciaSobreFuncionario(String empresaId, String departamentoId, String funcionarioId) {
        throw new AcessoEmpresaNegadoException();
    }
}
