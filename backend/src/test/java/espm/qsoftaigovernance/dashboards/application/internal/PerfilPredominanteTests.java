package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository.Contagem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PerfilPredominanteTests {

    @Test
    void calculaPredominanciaMesmoComMenosDeTrintaPerfis() {
        var maioria = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("P01", 1), new Contagem("P02", 15)));

        assertThat(maioria.estado()).isEqualTo("DISPONIVEL");
        assertThat(maioria.profileId()).isEqualTo("P02");
        assertThat(maioria.profileShare()).isEqualByComparingTo("0.9375");
        assertThat(maioria.regraId()).isEqualTo("REVISAR_USO_EQUIPE");
        assertThat(maioria.justificativa()).contains("mais ferramentas", "menos tokens");
    }

    @Test
    void naoInventaPredominanciaNoEmpateOuSemPerfis() {
        var empate = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("P01", 1), new Contagem("P02", 1)));
        assertThat(empate.estado()).isEqualTo("EMPATE");
        assertThat(empate.acao()).isNull();

        var semElegiveis = ConsultarPerfisIaService.perfilPredominante(List.of(new Contagem(null, 2)));
        assertThat(semElegiveis.estado()).isEqualTo("SEM_PERFIS_ELEGIVEIS");
        assertThat(semElegiveis.acao()).isNull();
    }
}
