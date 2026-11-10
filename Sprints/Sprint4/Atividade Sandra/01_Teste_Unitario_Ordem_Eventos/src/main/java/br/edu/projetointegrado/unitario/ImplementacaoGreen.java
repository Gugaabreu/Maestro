package br.edu.projetointegrado.unitario;

import java.util.List;

/** GREEN: verifica a ordem da sequência e se o horário não retrocede. */
public class ImplementacaoGreen {

    public boolean ordemConsistente(List<EventoProcesso> eventos) {
        if (eventos == null || eventos.isEmpty()) {
            return false;
        }

        for (int i = 1; i < eventos.size(); i++) {
            EventoProcesso anterior = eventos.get(i - 1);
            EventoProcesso atual = eventos.get(i);

            boolean sequenciaInvalida = atual.sequence() <= anterior.sequence();
            boolean horarioRetrocede = atual.timestamp().isBefore(anterior.timestamp());

            if (sequenciaInvalida || horarioRetrocede) {
                return false;
            }
        }

        return true;
    }
}
