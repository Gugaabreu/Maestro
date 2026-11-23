package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class ConsultarOportunidadesRecorrencia {

    private static final String FONTE = "AI_USAGE_LOGS";
    private static final String VERSAO = "recorrencia-contexto-v2";
    private static final String TITULO = "Uso frequente de IA";

    private final EscopoEmpresaUseCase escopo;
    private final ConsultarUsoRecorrente historico;
    private final IdentificadorContextoRecorrente identificador;
    private final ConfiguracaoRecorrencia configuracao;
    private final Clock clock;

    ConsultarOportunidadesRecorrencia(EscopoEmpresaUseCase escopo, ConsultarUsoRecorrente historico,
                                     IdentificadorContextoRecorrente identificador,
                                     ConfiguracaoRecorrencia configuracao, Clock clock) {
        this.escopo = escopo;
        this.historico = historico;
        this.identificador = identificador;
        this.configuracao = configuracao;
        this.clock = clock;
    }

    public Lista listar(String empresaId, YearMonth mes) {
        var analise = analisar(empresaId, mes);
        return new Lista(empresaId, analise.periodo(), FONTE, VERSAO, analise.minimoChamadas(),
                analise.origemLimiar(), analise.estado(),
                analise.cobertura(), analise.contextos().stream().map(Contexto::resumo).toList());
    }

    public Optional<Detalhe> detalhar(String empresaId, YearMonth mes, String contextoId) {
        var analise = analisar(empresaId, mes);
        return analise.contextos().stream()
                .filter(contexto -> contexto.resumo().contextoId().equals(contextoId))
                .findFirst()
                .map(contexto -> new Detalhe(empresaId, analise.periodo(), FONTE, VERSAO, analise.minimoChamadas(),
                        analise.origemLimiar(),
                        analise.cobertura(), detalhar(contexto, analise.minimoChamadas())));
    }

    public Simulacao simular(String empresaId, YearMonth mes, int minimoChamadas,
                             BigDecimal custoCriacaoSolucaoUsd, BigDecimal reducaoEsperadaPercentual) {
        exigirAdministradorDaEmpresa(empresaId);
        if (minimoChamadas < 1 || minimoChamadas > 100_000) {
            throw new ConsultaMetricasSegurancaInvalidaException("Verifique o limite da simulação.");
        }
        var periodo = periodo(mes, clock.instant());
        var custoSolucao = custoCriacaoSolucaoUsd;
        var reducaoEsperada = reducaoEsperadaPercentual;
        var inicio = LocalDateTime.ofInstant(periodo.inicioInclusivo(), ZoneOffset.UTC);
        var fim = LocalDateTime.ofInstant(periodo.fimExclusivo(), ZoneOffset.UTC);
        long contextos = 0;
        long chamadas = 0;
        long registrosSemPreco = 0;
        var custoAtual = BigDecimal.ZERO;
        for (var grupo : historico.consultar(empresaId, inicio, fim)) {
            if (!grupo.possuiContexto() || grupo.chamadas() < minimoChamadas) continue;
            contextos++;
            chamadas += grupo.chamadas();
            registrosSemPreco += grupo.registrosSemPreco();
            custoAtual = custoAtual.add(grupo.custoEstimadoUsd());
        }
        if (contextos == 0) {
            return new Simulacao(periodo, minimoChamadas, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, "SEM_CONTEXTOS_ATIVADOS");
        }
        if (custoSolucao == null || reducaoEsperada == null) {
            return new Simulacao(periodo, minimoChamadas, contextos, chamadas, null, null, null, null,
                    "PREMISSAS_INCOMPLETAS");
        }
        if (registrosSemPreco > 0) {
            return new Simulacao(periodo, minimoChamadas, contextos, chamadas, null, null, null, null,
                    "PRECOS_OU_TOKENS_INCOMPLETOS");
        }
        var reducao = custoAtual.multiply(reducaoEsperada)
                .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        var custoCriacao = custoSolucao.multiply(BigDecimal.valueOf(contextos));
        return new Simulacao(periodo, minimoChamadas, contextos, chamadas, custoAtual, reducao,
                custoCriacao, reducao.subtract(custoCriacao), "DISPONIVEL");
    }

    private Analise analisar(String empresaId, YearMonth mes) {
        exigirAdministradorDaEmpresa(empresaId);
        var periodo = periodo(mes, clock.instant());
        var settings = configuracao.consultar(empresaId);
        var minimo = settings.minimoChamadas();
        var mac = identificador.iniciar().orElseThrow(Indisponivel::new);
        var inicio = LocalDateTime.ofInstant(periodo.inicioInclusivo(), ZoneOffset.UTC);
        var fim = LocalDateTime.ofInstant(periodo.fimExclusivo(), ZoneOffset.UTC);
        var grupos = historico.consultar(empresaId, inicio, fim);
        var contextos = new ArrayList<Contexto>();
        long elegiveis = 0;
        long contextualizadas = 0;
        for (var grupo : grupos) {
            elegiveis += grupo.chamadas();
            if (!grupo.possuiContexto()) {
                continue;
            }
            contextualizadas += grupo.chamadas();
            if (grupo.chamadas() >= minimo) {
                var id = identificador.identificar(mac, VERSAO, empresaId, grupo.projetoId(), grupo.aplicacao());
                var titulo = grupo.rotuloDemonstracao() == null ? TITULO
                        : "Demonstração sintética · " + grupo.rotuloDemonstracao();
                contextos.add(new Contexto(new Resumo(id, titulo, grupo.chamadas(), evidencias(grupo),
                        custo(grupo)), grupo.registros()));
            }
        }
        contextos.sort(Comparator.comparing(contexto -> contexto.resumo().contextoId()));
        return new Analise(periodo, minimo, settings.configurado() ? "CONFIGURADO" : "PADRAO",
                estado(contextos, contextualizadas, minimo),
                new Cobertura(elegiveis, contextualizadas), contextos);
    }

    private void exigirAdministradorDaEmpresa(String empresaId) {
        var contexto = escopo.exigirConsultaMetricas(empresaId);
        if (contexto.funcionarioId() != null || contexto.departamentoPermitidoId() != null
                || contexto.usuarioIdAuditoria() != null) {
            throw new AcessoEmpresaNegadoException();
        }
    }

    private static Periodo periodo(YearMonth solicitado, Instant agora) {
        var atual = YearMonth.from(agora.atOffset(ZoneOffset.UTC));
        var mes = solicitado == null ? atual : solicitado;
        if (mes.isAfter(atual)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Verifique período e filtros da consulta de métricas.");
        }
        var inicio = mes.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        var fim = mes.equals(atual) ? agora : mes.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        return new Periodo(inicio, fim);
    }

    private static Estado estado(List<Contexto> contextos, long contextualizadas, int minimo) {
        if (!contextos.isEmpty()) {
            return Estado.OPORTUNIDADE_DISPONIVEL;
        }
        return contextualizadas < minimo ? Estado.DADOS_INSUFICIENTES : Estado.NENHUMA_OPORTUNIDADE;
    }

    private static Evidencias evidencias(ConsultarUsoRecorrente.Grupo grupo) {
        var pessoas = grupo.pessoasDistintas() < 5 ? new Pessoas(null, "GRUPO_PEQUENO_SUPRIMIDO")
                : new Pessoas(grupo.pessoasDistintas(), "DISPONIVEL");
        return new Evidencias(grupo.registros(), grupo.ferramentaPredominante(), grupo.modeloPredominante(),
                grupo.departamentos(), pessoas, grupo.tokensEntradaMedios(), grupo.tokensSaidaMedios());
    }

    private static Custo custo(ConsultarUsoRecorrente.Grupo grupo) {
        return grupo.registrosSemPreco() > 0 ? new Custo(null, "PRECOS_OU_TOKENS_INCOMPLETOS")
                : new Custo(grupo.custoEstimadoUsd(), "DISPONIVEL");
    }

    private static Oportunidade detalhar(Contexto contexto, int minimoChamadas) {
        var resumo = contexto.resumo();
        return new Oportunidade(resumo.contextoId(), resumo.titulo(), resumo.chamadas(),
                resumo.evidencias(), resumo.custoEstimado(),
                new Proposta("SKILL_CORPORATIVA",
                        "Confira com a equipe se os pedidos à IA servem para a mesma tarefa, usam informações "
                                + "parecidas e buscam o mesmo resultado. Se for o caso, teste um modelo de trabalho "
                                + "em poucos casos. Se forem tarefas diferentes ou ainda houver dúvidas, "
                                + "reúna exemplos e acompanhe o uso."),
                "Foram %d pedidos à IA no mesmo projeto e aplicativo neste mês. A análise considera grupos com %d pedidos ou mais."
                        .formatted(resumo.chamadas(), minimoChamadas),
                List.of("Entram na contagem os pedidos que deram certo e seguiram as regras da empresa.",
                        "Para saber se o modelo de trabalho ajuda, compare os resultados do teste antes de adotá-lo."));
    }

    public enum Estado { OPORTUNIDADE_DISPONIVEL, NENHUMA_OPORTUNIDADE, DADOS_INSUFICIENTES }

    public static final class Indisponivel extends RuntimeException {}

    public record Periodo(Instant inicioInclusivo, Instant fimExclusivo) {}
    public record Cobertura(long chamadasElegiveis, long chamadasContextualizadas) {}
    public record Resumo(String contextoId, String titulo, long chamadas, Evidencias evidencias,
                         Custo custoEstimado) {}
    public record Pessoas(Long quantidade, String estado) {}
    public record Evidencias(long registrosConsolidados, String ferramentaPredominante, String modeloPredominante,
                             String departamentos, Pessoas pessoas, BigDecimal tokensEntradaMediosPorChamada,
                             BigDecimal tokensSaidaMediosPorChamada) {}
    public record Custo(BigDecimal valorUsd, String estadoEconomico) {}
    public record Proposta(String tipo, String acao) {}
    public record Oportunidade(String contextoId, String titulo, long chamadas, Evidencias evidencias, Custo custoEstimado,
                               Proposta proposta, String justificativa, List<String> limitacoes) {}
    public record Lista(String empresaId, Periodo periodo, String fonte, String versaoRegra, int minimoChamadas,
                        String origemLimiar,
                        Estado estado, Cobertura cobertura, List<Resumo> oportunidades) {}
    public record Detalhe(String empresaId, Periodo periodo, String fonte, String versaoRegra, int minimoChamadas,
                          String origemLimiar,
                           Cobertura cobertura, Oportunidade oportunidade) {}
    public record Simulacao(Periodo periodo, int minimoChamadas, long contextosAtivados,
                            long chamadasNosContextos, BigDecimal custoAtualEstimadoUsd,
                            BigDecimal reducaoPotencialUsd, BigDecimal custoCriacaoTotalUsd,
                            BigDecimal saldoEstimadoUsd, String estadoEconomico) {}

    private record Contexto(Resumo resumo, long registros) {}
    private record Analise(Periodo periodo, int minimoChamadas, String origemLimiar, Estado estado,
                           Cobertura cobertura, List<Contexto> contextos) {}
}
