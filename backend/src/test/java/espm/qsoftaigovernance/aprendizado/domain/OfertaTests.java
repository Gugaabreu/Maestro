package espm.qsoftaigovernance.aprendizado.domain;

import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.EXPIRADA;
import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.INICIADA;
import static org.assertj.core.api.Assertions.assertThat;

import espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OfertaTests {
    private static final Instant OFERTA = Instant.parse("2026-10-01T13:00:00Z");

    @ParameterizedTest
    @EnumSource(value = Estado.class, names = {"OFERECIDA", "INICIADA"})
    void ofertaAbertaExpiraAoCompletarTrintaDiasDesdeUltimaInteracao(Estado estado) {
        var oferta = oferta(estado);
        var ultimaInteracao = OFERTA.plus(3, ChronoUnit.DAYS);
        var limite = ultimaInteracao.plus(30, ChronoUnit.DAYS);

        assertThat(oferta.estadoEm(limite.minusSeconds(1), ultimaInteracao)).isEqualTo(estado);
        assertThat(oferta.estadoEm(limite, ultimaInteracao)).isEqualTo(EXPIRADA);
    }

    @ParameterizedTest
    @EnumSource(value = Estado.class, names = {"CONCLUIDA", "DISPENSADA"})
    void passagemDoTempoPreservaEstadoTerminalRegistrado(Estado estado) {
        assertThat(oferta(estado).estadoEm(OFERTA.plus(40, ChronoUnit.DAYS), OFERTA)).isEqualTo(estado);
    }

    @ParameterizedTest
    @CsvSource({
            "OFERECIDA, 0, false", "INICIADA, 0, true", "INICIADA, 2, true",
            "INICIADA, 3, false", "CONCLUIDA, 2, true", "CONCLUIDA, 3, false",
            "DISPENSADA, 1, false", "EXPIRADA, 1, false"
    })
    void autorizaAvaliacaoApenasNoEstadoAplicavelEDentroDoLimite(Estado estado, int tentativas, boolean aceita) {
        assertThat(oferta(estado).aceitaAvaliacao(estado, tentativas)).isEqualTo(aceita);
    }

    @Test
    void usaEstadoEfetivoAoBloquearSubmissaoDeOfertaAbertaExpirada() {
        var oferta = oferta(INICIADA);
        var estadoAtual = oferta.estadoEm(OFERTA.plus(30, ChronoUnit.DAYS), OFERTA);

        assertThat(oferta.aceitaAvaliacao(estadoAtual, 0)).isFalse();
    }

    private static Oferta oferta(Estado estado) {
        return new Oferta(UUID.randomUUID(), UUID.randomUUID(), null, estado, OFERTA, "2026-10");
    }
}
