package espm.qsoftaigovernance.identidade;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatoIdentificadorTests {

    @Test
    void aceitaIdentificadoresDentroDoLimiteInclusiveUnicodeValido() {
        assertThat(FormatoIdentificador.valido("EMP-1", 64)).isTrue();
        assertThat(FormatoIdentificador.valido("\uD83D\uDE80", 2)).isTrue();
    }

    @Test
    void rejeitaFormatoInvalidoEmTodosOsPontosDeEntrada() {
        assertThat(FormatoIdentificador.valido(null, 64)).isFalse();
        assertThat(FormatoIdentificador.valido(" ", 64)).isFalse();
        assertThat(FormatoIdentificador.valido("ABC", 2)).isFalse();
        assertThat(FormatoIdentificador.valido("A\0B", 64)).isFalse();
        assertThat(FormatoIdentificador.valido("\uD83D", 64)).isFalse();
        assertThat(FormatoIdentificador.valido("\uDE80", 64)).isFalse();
    }
}
