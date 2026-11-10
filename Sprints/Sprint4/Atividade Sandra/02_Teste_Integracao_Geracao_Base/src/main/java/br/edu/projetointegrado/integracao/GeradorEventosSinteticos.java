package br.edu.projetointegrado.integracao;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Gera eventos artificiais e determinísticos quando recebe a mesma seed. */
public class GeradorEventosSinteticos {

    private static final String[] ATIVIDADES = {
            "Receber solicitacao",
            "Analisar solicitacao",
            "Finalizar solicitacao"
    };

    public List<EventoSintetico> gerar(int quantidade, long seed) {
        Random random = new Random(seed);
        List<EventoSintetico> eventos = new ArrayList<>();
        LocalDateTime inicio = LocalDateTime.of(2026, 11, 4, 9, 0);

        for (int i = 0; i < quantidade; i++) {
            String atividade = ATIVIDADES[random.nextInt(ATIVIDADES.length)];
            eventos.add(new EventoSintetico(
                    "EMP-001",
                    "PROC-001",
                    "CASE-001",
                    atividade,
                    i + 1,
                    inicio.plusMinutes(i * 15L),
                    "SYNTHETIC"
            ));
        }

        return List.copyOf(eventos);
    }
}
