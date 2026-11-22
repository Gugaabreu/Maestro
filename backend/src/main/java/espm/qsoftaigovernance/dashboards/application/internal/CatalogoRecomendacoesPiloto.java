package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Grupo;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Maioria;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Acao;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.EstadoMl;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Evidencia;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Origem;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository.Snapshot;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.MODEL_VERSION;

final class CatalogoRecomendacoesPiloto {
    private static final String VERSAO = "sui315-piloto-1.0.1";
    static final String REVISAR_USO = "REVISAR_USO_PROPRIO";
    static final String EXPLORAR = "EXPLORAR_CATALOGO_APROVADO";
    static final String ADOCAO = "REVISAR_ADOCAO_AGREGADA";
    static final String FATURAMENTO = "REVISAR_FATURAMENTO_SEM_MODELO";
    private static final String LIMITE_ML = "Demonstração sintética. O padrão de uso não mede competência nem produtividade.";

    private CatalogoRecomendacoesPiloto() { }

    static Snapshot pessoal(String departamento, Inferencia perfil, boolean catalogoAprovado) {
        if (!elegivel(perfil)) return new Snapshot(departamento, EstadoMl.INDISPONIVEL, null, List.of(), List.of(), List.of());
        var evidencias = evidenciasPessoais(perfil);
        var revisar = ml(REVISAR_USO, perfil.profileId(), "Revisar seus hábitos de uso de IA",
                "Use os indicadores da janela para decidir quais práticas vale manter.", evidencias);
        if (!catalogoAprovado) {
            return new Snapshot(departamento, EstadoMl.DISPONIVEL, null, List.of(), ordenar(List.of(revisar)), List.of(REVISAR_USO));
        }
        var explorarPrimeiro = "P01".equals(perfil.profileId());
        var motivo = explorarPrimeiro
                ? "Seu perfil tem menor diversidade de ferramentas. Comece pelo catálogo aprovado para conhecer opções da sua área."
                : "Há ferramentas aprovadas para sua área. Depois de revisar seu uso, consulte o catálogo se quiser conhecer outras opções.";
        var explorar = ml(EXPLORAR, perfil.profileId(), "Explorar o catálogo de ferramentas aprovadas", motivo, evidencias);
        var acoes = explorarPrimeiro ? List.of(explorar, revisar) : List.of(revisar, explorar);
        return new Snapshot(departamento, EstadoMl.DISPONIVEL, null, List.of(), ordenar(acoes), List.of(REVISAR_USO, EXPLORAR));
    }

    static Snapshot agregado(String departamento, List<Grupo> grupos, boolean catalogoAprovado, ResultadoMetricasMvp custo) {
        var esperados = ConsultarPerfisIaUseCase.perfisPublicados(MODEL_VERSION).size();
        var publicavel = grupos != null && grupos.size() == esperados;
        var acoes = new ArrayList<Acao>();
        var referencia = new ArrayList<String>();
        var estado = publicavel ? EstadoMl.SEM_ACAO_ELEGIVEL : EstadoMl.INDISPONIVEL;
        if (publicavel && catalogoAprovado) {
            acoes.add(ml(ADOCAO, null, "Revisar a adoção de ferramentas aprovadas",
                    "Use a distribuição agregada para orientar a conversa sobre diferentes padrões de uso.",
                    evidenciasAgregadas(grupos)));
            referencia.add(ADOCAO);
            estado = EstadoMl.DISPONIVEL;
        }
        var estadoFinOps = adicionarFinOps(custo, acoes, referencia);
        return new Snapshot(departamento, estado, estadoFinOps, publicavel ? grupos : List.of(), ordenar(acoes), List.copyOf(referencia));
    }

    private static ResultadoMetricasMvp.Estado adicionarFinOps(ResultadoMetricasMvp custo, List<Acao> acoes, List<String> referencia) {
        if (custo == null) return null;
        var metrica = custo.metricas().getFirst();
        if (metrica.estado() != ResultadoMetricasMvp.Estado.CONCLUSIVO || !metrica.cobertura().completa()
                || metrica.valor() == null) return ResultadoMetricasMvp.Estado.INCONCLUSIVO;
        if (metrica.valor().signum() <= 0) return ResultadoMetricasMvp.Estado.CONCLUSIVO;
        var evidencia = new Evidencia(metrica.metricId(), "ai_billing", metrica.valor(),
                metrica.unidade(), custo.formulaVersion(), metrica.cobertura());
        acoes.add(new Acao(Origem.DETERMINISTICA, FATURAMENTO, VERSAO, 0, null, null,
                "Revisar a atribuição das faturas sem modelo identificado",
                "A MET-08 indica faturamento registrado sem modelo identificado na janela.",
                List.of(evidencia), "A evidência é empresarial. Não representa desperdício, economia ou custo individual."));
        referencia.add(FATURAMENTO);
        return ResultadoMetricasMvp.Estado.CONCLUSIVO;
    }

    static List<Acao> ordenar(List<Acao> acoes) {
        return IntStream.range(0, acoes.size()).mapToObj(i -> acoes.get(i).naPrioridade(i + 1)).toList();
    }

    static boolean elegivel(Inferencia perfil) {
        return perfil != null && "ELIGIBLE".equals(perfil.profileStatus())
                && "FIVE_OR_MORE_REQUESTS".equals(perfil.usageEvidenceBand());
    }

    static Maioria orientacaoMaioria(String perfil, BigDecimal participacao, long quantidade, long elegiveis) {
        var motivo = switch (perfil) {
            case "P01" -> "O perfil mais frequente concentra o uso em menos ferramentas e usa mais tokens por chamada. Converse com a equipe sobre quais práticas atendem às tarefas antes de propor mudanças.";
            case "ER" -> "O perfil mais frequente escreve pedidos mais longos e usa IA em mais dias do período. Converse com a equipe sobre quais práticas atendem às tarefas antes de propor mudanças.";
            case "EL" -> "O perfil mais frequente escreve pedidos mais longos e concentra o uso em menos dias. Converse com a equipe sobre quando cada prática ajuda e o que vale manter.";
            case "BR" -> "O perfil mais frequente escreve pedidos mais curtos e usa IA em mais dias do período. Converse com a equipe sobre quais práticas atendem às tarefas antes de propor mudanças.";
            case "BL" -> "O perfil mais frequente escreve pedidos mais curtos e concentra o uso em menos dias. Converse com a equipe sobre quando cada prática ajuda e o que vale manter.";
            default -> "O perfil mais frequente usa mais ferramentas e menos tokens por chamada. Converse com a equipe sobre quando cada ferramenta ajuda e quais práticas vale manter.";
        };
        return new Maioria("DISPONIVEL", perfil, participacao, quantidade, elegiveis, "REVISAR_USO_EQUIPE",
                "Revisar os hábitos de uso de IA com a equipe", motivo);
    }

    private static Acao ml(String regra, String perfil, String acao, String justificativa, List<Evidencia> evidencias) {
        return new Acao(Origem.ML, regra, VERSAO, 0, perfil, MODEL_VERSION, acao, justificativa, evidencias, LIMITE_ML);
    }

    private static List<Evidencia> evidenciasPessoais(Inferencia perfil) {
        var evidencias = new ArrayList<Evidencia>();
        evidencias.add(mlEvidencia("usage_evidence_band", perfil.usageEvidenceBand(), null));
        evidencias.add(mlEvidencia("tokens_per_request_3m", perfil.tokensPerRequest(), "TOKENS_POR_CHAMADA"));
        if (perfil.distinctTools() != null) {
            evidencias.add(mlEvidencia("distinct_tools_3m", perfil.distinctTools(), "FERRAMENTAS"));
        }
        if (perfil.successRate() != null) {
            evidencias.add(mlEvidencia("success_rate_3m", perfil.successRate(), "PROPORCAO"));
        }
        if (perfil.activeDays() != null) {
            evidencias.add(mlEvidencia("active_days_3m", perfil.activeDays(), "DIAS"));
        }
        return List.copyOf(evidencias);
    }

    private static List<Evidencia> evidenciasAgregadas(List<Grupo> grupos) {
        var evidencias = new ArrayList<Evidencia>();
        evidencias.add(mlEvidencia("eligible_count", grupos.getFirst().eligibleCount(), "COLABORADORES"));
        for (var grupo : grupos) {
            evidencias.add(mlEvidencia("profile_share_" + grupo.profileId(), grupo.profileShare(), "PROPORCAO"));
        }
        return List.copyOf(evidencias);
    }

    private static Evidencia mlEvidencia(String chave, Object valor, String unidade) {
        return new Evidencia(chave, "SUI-377", valor, unidade, MODEL_VERSION, null);
    }
}
