package espm.qsoftaigovernance.aprendizado.application;

import java.util.List;

public interface GerarLicoesUseCase {
    Resultado gerar(List<Par> pares);

    record Par(String codigoTecnica, String perfil) { }

    record Resultado(List<Item> publicadas, List<Item> reprovadas) { }

    record Item(Par par, Situacao situacao) {
        public boolean disponivel() {
            return situacao == Situacao.PUBLICADA || situacao == Situacao.JA_PUBLICADA;
        }
    }

    enum Situacao {
        PUBLICADA, JA_PUBLICADA, FONTE_INDISPONIVEL, GERACAO_INDISPONIVEL, RESPOSTA_INVALIDA, FORA_DA_CURADORIA
    }
}
