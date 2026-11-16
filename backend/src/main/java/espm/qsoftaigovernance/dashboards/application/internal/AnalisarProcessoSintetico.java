package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Estado;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Etapa;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Evidencias;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Fonte;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Proposta;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Resultado;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Variante;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Caso;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Evento;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Processo;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class AnalisarProcessoSintetico {
    public static final String VERSAO = "sui379-diagnostico-1.0.0";
    private static final String EXCECAO = "Encaminhar para análise especializada";

    private AnalisarProcessoSintetico() { }

    public static Resultado analisar(Processo processo, Fonte fonte) {
        var total = processo.casos().size();
        var sequencias = processo.casos().stream().filter(AnalisarProcessoSintetico::sequenciaValida)
                .map(caso -> caso.eventos().stream().map(e -> new Etapa(e.atividade(), e.papel())).toList()).toList();
        var duracoes = (int) processo.casos().stream().filter(AnalisarProcessoSintetico::duracaoValida).count();
        var incompletos = (int) processo.casos().stream().flatMap(caso -> caso.eventos().stream())
                .filter(AnalisarProcessoSintetico::eventoIncompleto).count();
        if (sequencias.size() < fonte.minimoCasos()) {
            var estado = total < fonte.minimoCasos() ? Estado.AMOSTRA_INSUFICIENTE : Estado.DADOS_INCOMPLETOS;
            return resultado(processo, fonte, estado,
                    new Evidencias(total, sequencias.size(), duracoes, incompletos, null, null, null, null, List.of()));
        }

        var observacoes = observar(sequencias);
        var estado = classificar(sequencias.size(), observacoes);
        return resultado(processo, fonte, estado, new Evidencias(total, sequencias.size(), duracoes, incompletos,
                observacoes.atividade(), observacoes.repetidos(), observacoes.excecoes(), observacoes.duplas(),
                observacoes.variantes()));
    }

    private static boolean sequenciaValida(Caso caso) {
        return caso.eventos().stream().allMatch(e -> e.atividade() != null);
    }

    private static boolean duracaoValida(Caso caso) {
        return caso.eventos().stream().allMatch(e -> e.duracaoSegundos() != null);
    }

    private static boolean eventoIncompleto(Evento evento) {
        return evento.atividade() == null || evento.duracaoSegundos() == null;
    }

    private static Observacoes observar(List<List<Etapa>> sequencias) {
        var porAtividade = new TreeMap<String, Integer>();
        var rotas = new LinkedHashMap<List<Etapa>, Integer>();
        int repetidos = 0;
        int excecoes = 0;
        int duplas = 0;
        for (var etapas : sequencias) {
            rotas.merge(etapas, 1, Integer::sum);
            var repeticoes = etapasRepetidas(etapas);
            if (!repeticoes.isEmpty()) repetidos++;
            for (var atividade : repeticoes) porAtividade.merge(atividade, 1, Integer::sum);
            if (etapas.stream().anyMatch(e -> EXCECAO.equals(e.atividade()))) excecoes++;
            if (temConferenciaEntrePapeis(etapas)) duplas++;
        }
        var atividade = porAtividade.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        var variantes = rotas.entrySet().stream().sorted(Map.Entry.<List<Etapa>, Integer>comparingByValue().reversed())
                .map(item -> new Variante(item.getValue(), item.getKey())).toList();
        return new Observacoes(atividade, repetidos, excecoes, duplas, variantes);
    }

    private static Set<String> etapasRepetidas(List<Etapa> etapas) {
        var vistas = new HashSet<Etapa>();
        return etapas.stream().filter(etapa -> !vistas.add(etapa)).map(Etapa::atividade).collect(Collectors.toSet());
    }

    private static boolean temConferenciaEntrePapeis(List<Etapa> etapas) {
        var papeis = new HashMap<String, String>();
        for (var etapa : etapas) {
            var primeiroPapel = papeis.putIfAbsent(etapa.atividade(), etapa.papel());
            if (primeiroPapel != null && !primeiroPapel.equals(etapa.papel())) return true;
        }
        return false;
    }

    private static Estado classificar(int casos, Observacoes dados) {
        if (dados.repetidos() * 2 > casos) return Estado.REPETICAO_PREDOMINANTE;
        if (dados.repetidos() > 0) {
            return dados.excecoes() > 0 ? Estado.REPETICAO_PARCIAL_COM_EXCECOES : Estado.REPETICAO_PARCIAL;
        }
        if (dados.duplas() > 0) return Estado.DUPLA_CONFERENCIA_OBSERVADA;
        return dados.excecoes() > 0 ? Estado.ROTA_EXCEPCIONAL_OBSERVADA : Estado.SEM_PADRAO_OBSERVADO;
    }

    private static Resultado resultado(Processo processo, Fonte fonte, Estado estado, Evidencias evidencias) {
        return new Resultado(processo.empresa(), processo.id(), processo.nome(), estado, fonte, evidencias, proposta(estado));
    }

    private static Proposta proposta(Estado estado) {
        return switch (estado) {
            case REPETICAO_PREDOMINANTE -> new Proposta("Testar uma lista de conferência na primeira análise",
                    "Uma lista do que conferir logo no início pode evitar que a equipe volte à mesma etapa.",
                    "Use a lista em alguns casos semelhantes. Compare com casos anteriores e peça à equipe que anote por que precisou voltar à etapa.",
                    "Compare, antes e depois, a parcela de casos em que a mesma etapa foi repetida pela mesma função.",
                    "Mantenha as conferências obrigatórias e registre as correções e exceções.");
            case REPETICAO_PARCIAL_COM_EXCECOES, ROTA_EXCEPCIONAL_OBSERVADA -> new Proposta(
                    "Rever quando chamar um especialista",
                    "Uma regra clara pode ajudar a equipe a decidir quais casos precisam de um especialista.",
                    "Compare a decisão atual com a nova regra em casos parecidos. Peça à equipe para revisar as duas decisões.",
                    "Compare a parcela de encaminhamentos que a equipe considera corretos.",
                    "Mantenha o encaminhamento ao especialista e deixe a decisão final com a equipe.");
            case REPETICAO_PARCIAL -> new Proposta("Entender por que a equipe volta à etapa",
                    "Os casos que voltam à etapa podem ter um motivo em comum.",
                    "Compare casos que voltaram à etapa com os que seguiram em frente. Anote os motivos que a equipe confirmou.",
                    "Veja em que parcela dos retornos a equipe conseguiu confirmar o motivo.",
                    "Mantenha o processo atual enquanto reúne os exemplos.");
            default -> null;
        };
    }

    private record Observacoes(String atividade, int repetidos, int excecoes, int duplas, List<Variante> variantes) { }
}
