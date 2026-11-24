package espm.qsoftaigovernance.dashboards.application;

import java.time.LocalDate;
import java.util.List;

/** Guia pessoal baseado no perfil publicado e no catálogo curado. */
public interface PerfilUsoGuiaUseCase {
    Guia consultarPessoal(String empresa, LocalDate periodo);

    record Sugestao(String codigoLicao, String titulo, String justificativa, Origem origem, Base base,
                    String regra, String evidencia) { }
    record Guia(LocalDate periodo, String statusPerfil, String profileId, String profileName,
                String modelVersion, String previousProfileId, String estadoComparacao, List<Sugestao> sugestoes) { }
    enum Origem { REGRA_CATALOGO, ORIENTACAO_GERAL }
    enum Base { MODELO_ML, SEM_PERFIL }
}
