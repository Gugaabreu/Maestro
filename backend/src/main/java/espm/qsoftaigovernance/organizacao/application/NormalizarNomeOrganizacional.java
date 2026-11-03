package espm.qsoftaigovernance.organizacao.application;

import espm.qsoftaigovernance.organizacao.domain.NormalizacaoNomeOrganizacional;

/**
 * Contrato público para aplicar a normalização canônica de nomes organizacionais.
 */
public final class NormalizarNomeOrganizacional {

    private NormalizarNomeOrganizacional() {
    }

    public static String normalizar(String nome) {
        return NormalizacaoNomeOrganizacional.normalizar(nome);
    }

    public static String removerEspacosDeBorda(String nome) {
        return NormalizacaoNomeOrganizacional.removerEspacosDeBorda(nome);
    }
}
