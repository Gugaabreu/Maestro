package espm.qsoftaigovernance.dashboards.application;

import java.util.List;

public interface ConsultarDiagnosticoProcessoUseCase {
    Resultado consultar(String empresa, String processo);

    enum Estado {
        REPETICAO_PREDOMINANTE, REPETICAO_PARCIAL_COM_EXCECOES, REPETICAO_PARCIAL,
        DUPLA_CONFERENCIA_OBSERVADA, ROTA_EXCEPCIONAL_OBSERVADA, SEM_PADRAO_OBSERVADO,
        AMOSTRA_INSUFICIENTE, DADOS_INCOMPLETOS, INDISPONIVEL
    }

    record Resultado(String empresaId, String processoId, String processo, Estado estado, Fonte fonte,
                     Evidencias evidencias, Proposta proposta) { }

    record Fonte(String tipo, String versao, String sha256Eventos, String versaoRegras, int minimoCasos) { }

    record Evidencias(int casos, int casosComSequenciaValida, int casosComDuracaoValida, int eventosIncompletos,
                      String atividadeRecorrente, Integer casosComRepeticao, Integer casosComRotaExcepcional,
                      Integer casosComDuplaConferencia, List<Variante> variantes) { }

    record Variante(int casos, List<Etapa> etapas) { }

    record Etapa(String atividade, String papel) { }

    record Proposta(String acao, String hipotese, String experimento, String metrica, String restricao) { }
}
