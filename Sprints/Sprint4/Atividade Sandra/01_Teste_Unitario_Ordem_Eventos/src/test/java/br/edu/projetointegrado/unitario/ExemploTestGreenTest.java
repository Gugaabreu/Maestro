package br.edu.projetointegrado.unitario;

import org.junit.jupiter.api.RepeatedTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Executa os mesmos dois cenários três vezes contra ImplementacaoGreen. */
public class ExemploTestGreenTest {

    private final ImplementacaoGreen implementacao = new ImplementacaoGreen();

    @RepeatedTest(value = 3, name = "Sequência válida - repetição {currentRepetition}/{totalRepetitions}")
    void deveAceitarSequenciaComHorariosCrescentes() {
        // Arrange: três atividades na ordem temporal correta.
        List<EventoProcesso> eventos = sequenciaValida();

        // Act: valida a sequência de eventos.
        boolean resultado = implementacao.ordemConsistente(eventos);

        // Assert: a sequência válida deve ser aceita.
        assertTrue(resultado, "Uma sequência cronológica válida deveria ser aceita.");
    }

    @RepeatedTest(value = 3, name = "Inversão temporal - repetição {currentRepetition}/{totalRepetitions}")
    void deveRejeitarSequenciaComHorarioRetrocedendo() {
        // Arrange: a sequência numérica aumenta, mas o último horário volta para 09:10.
        List<EventoProcesso> eventos = sequenciaComInversaoTemporal();

        // Act: valida a sequência de eventos.
        boolean resultado = implementacao.ordemConsistente(eventos);

        // Assert: a sequência temporalmente inválida deve ser rejeitada.
        assertFalse(resultado, "Uma sequência com horário retrocedendo deveria ser rejeitada.");
    }

    private List<EventoProcesso> sequenciaValida() {
        return List.of(
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Receber solicitação", 1,
                        LocalDateTime.parse("2026-11-04T09:00:00")),
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Analisar solicitação", 2,
                        LocalDateTime.parse("2026-11-04T09:15:00")),
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Finalizar solicitação", 3,
                        LocalDateTime.parse("2026-11-04T09:30:00"))
        );
    }

    private List<EventoProcesso> sequenciaComInversaoTemporal() {
        return List.of(
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Receber solicitação", 1,
                        LocalDateTime.parse("2026-11-04T09:00:00")),
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Analisar solicitação", 2,
                        LocalDateTime.parse("2026-11-04T09:15:00")),
                new EventoProcesso("EMP-001", "PROC-001", "CASE-001", "Finalizar solicitação", 3,
                        LocalDateTime.parse("2026-11-04T09:10:00"))
        );
    }

}
