package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository.Contagem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Geração k-means anterior, ainda consultável pela versão explícita. */
class PerfilPredominanteTests {
    private static final String KMEANS = ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION;


    @Test
    void calculaPredominanciaMesmoComMenosDeTrintaPerfis() {
        var maioria = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("P01", 1), new Contagem("P02", 15)), KMEANS);

        assertThat(maioria.estado()).isEqualTo("DISPONIVEL");
        assertThat(maioria.profileId()).isEqualTo("P02");
        assertThat(maioria.profileShare()).isEqualByComparingTo("0.9375");
        assertThat(maioria.regraId()).isEqualTo("REVISAR_USO_EQUIPE");
        assertThat(maioria.justificativa()).contains("mais ferramentas", "menos tokens");
    }

    @Test
    void naoInventaPredominanciaNoEmpateOuSemPerfis() {
        var empate = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("P01", 1), new Contagem("P02", 1)), KMEANS);
        assertThat(empate.estado()).isEqualTo("EMPATE");
        assertThat(empate.acao()).isNull();

        var semElegiveis = ConsultarPerfisIaService.perfilPredominante(List.of(new Contagem(null, 2)), KMEANS);
        assertThat(semElegiveis.estado()).isEqualTo("SEM_PERFIS_ELEGIVEIS");
        assertThat(semElegiveis.acao()).isNull();
    }
}
