package espm.qsoftaigovernance.ingestao.infrastructure;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RotulosSinteticosTests {

    @Test
    void corrigeApenasRotulosConhecidosDaCarga() {
        assertThat(RotulosSinteticos.corrigir("NexoCode Solucoes")).isEqualTo("NexoCode Soluções");
        assertThat(RotulosSinteticos.corrigir("OPERACOES BANCARIAS")).isEqualTo("OPERAÇÕES BANCÁRIAS");
        assertThat(RotulosSinteticos.corrigir("Analista Juridico")).isEqualTo("Analista Jurídico");
        assertThat(RotulosSinteticos.corrigir("Junior")).isEqualTo("Júnior");
        assertThat(RotulosSinteticos.corrigir("C01")).isEqualTo("C01");
        assertThat(RotulosSinteticos.corrigir("NAO_ESPECIFICADO")).isEqualTo("NAO_ESPECIFICADO");
    }
}
