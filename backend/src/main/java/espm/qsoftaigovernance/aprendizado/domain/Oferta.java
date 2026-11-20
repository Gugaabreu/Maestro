package espm.qsoftaigovernance.aprendizado.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

public record Oferta(UUID id, UUID licaoId, UUID regraId, Estado estado, Instant oferecidaEm, String periodo) {
    public enum Estado { OFERECIDA, INICIADA, CONCLUIDA, DISPENSADA, EXPIRADA }
    public enum Passo { TEORIA, CONCEITO, PRATICA, DESAFIO }
    public static final int LIMITE_TENTATIVAS = 3;

    public Estado estadoEm(Instant agora, Instant ultimaInteracao) {
        if (aberta() && !ultimaInteracao.plus(30, ChronoUnit.DAYS).isAfter(agora)) {
            return Estado.EXPIRADA;
        }
        return estado;
    }

    public boolean aberta() {
        return estado == Estado.OFERECIDA || estado == Estado.INICIADA;
    }

    public boolean aceitaAvaliacao(Estado estadoAtual, int tentativas) {
        return (estadoAtual == Estado.INICIADA || estadoAtual == Estado.CONCLUIDA)
                && tentativas < LIMITE_TENTATIVAS;
    }
}
