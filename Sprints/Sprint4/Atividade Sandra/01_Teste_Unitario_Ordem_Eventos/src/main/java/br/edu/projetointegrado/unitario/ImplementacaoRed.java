package br.edu.projetointegrado.unitario;

import java.util.List;

/**
 * RED: implementação propositalmente incompleta.
 * Ela verifica se a sequência numérica aumenta, mas ignora os horários.
 * Por isso, deixa passar uma atividade com timestamp anterior à atividade precedente.
 */
public class ImplementacaoRed {

    public boolean ordemConsistente(List<EventoProcesso> eventos) {
        if (eventos == null || eventos.isEmpty()) {
            return false;
        }

        for (int i = 1; i < eventos.size(); i++) {
            EventoProcesso anterior = eventos.get(i - 1);
            EventoProcesso atual = eventos.get(i);

            // Defeito didático RED: a sequência é conferida, mas o horário não.
            if (atual.sequence() <= anterior.sequence()) {
                return false;
            }
        }

        return true;
    }
}
