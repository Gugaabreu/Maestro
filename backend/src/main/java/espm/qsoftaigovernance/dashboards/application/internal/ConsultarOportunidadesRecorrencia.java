package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConfiguracaoLimiarRecorrencia;
import espm.qsoftaigovernance.dashboards.application.spi.ConfiguracaoLimiarRecorrenciaRepository;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.math.BigDecimal;

@Service
public class ConsultarOportunidadesRecorrencia {

    private static final String FONTE = "AI_USAGE_LOGS";
    private static final String VERSAO = "recorrencia-contexto-v2";
    private static final String TITULO = "Uso frequente de IA";

    private final EscopoEmpresaUseCase escopo;
    private final ConsultarUsoRecorrente historico;
    private final IdentificadorContextoRecorrente identificador;
    private final Clock clock;
    private final ConfiguracaoLimiarRecorrenciaRepository configuracoes;

    @Autowired
    ConsultarOportunidadesRecorrencia(EscopoEmpresaUseCase escopo, ConsultarUsoRecorrente historico,
                                     IdentificadorContextoRecorrente identificador, Clock clock,
                                     ConfiguracaoLimiarRecorrenciaRepository configuracoes) {
        this.escopo = escopo;
        this.historico = historico;
        this.identificador = identificador;
        this.clock = clock;
        this.configuracoes = configuracoes;
    }

    ConsultarOportunidadesRecorrencia(EscopoEmpresaUseCase escopo, ConsultarUsoRecorrente historico,
                                      IdentificadorContextoRecorrente identificador, Clock clock) {
        this(escopo, historico, identificador, clock, empresa -> Optional.empty());
    }

    public Lista listar(String empresaId, YearMonth mes) {
        var analise = analisar(empresaId, mes);
        return new Lista(empresaId, analise.periodo(), FONTE, VERSAO, analise.configuracao().minimoChamadas(),
                analise.configuracao().origem(), analise.estado(),
                analise.cobertura(), analise.contextos().stream().map(Contexto::resumo).toList());
    }

    public Optional<Detalhe> detalhar(String empresaId, YearMonth mes, String contextoId) {
        var analise = analisar(empresaId, mes);
        return analise.contextos().stream()
                .filter(contexto -> contexto.resumo().contextoId().equals(contextoId))
                .findFirst()
                .map(contexto -> new Detalhe(empresaId, analise.periodo(), FONTE, VERSAO, analise.configuracao().minimoChamadas(),
                        analise.configuracao().origem(),
                        analise.cobertura(), detalhar(contexto, analise.configuracao().minimoChamadas())));
    }

    private Analise analisar(String empresaId, YearMonth mes) {
        exigirAdministradorDaEmpresa(empresaId);
        var periodo = periodo(mes, clock.instant());
        var configuracao = configuracoes.consultar(empresaId).orElse(ConfiguracaoLimiarRecorrencia.PADRAO);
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
            if (grupo.chamadas() >= configuracao.minimoChamadas()) {
                var id = identificador.identificar(mac, VERSAO, empresaId, grupo.projetoId(), grupo.aplicacao());
                contextos.add(new Contexto(new Resumo(id, TITULO, grupo.chamadas()), grupo.registros()));
            }
        }
        contextos.sort(Comparator.comparing(contexto -> contexto.resumo().contextoId()));
        return new Analise(periodo, configuracao, estado(contextos, contextualizadas, configuracao.minimoChamadas()),
                new Cobertura(elegiveis, contextualizadas), contextos);
    }

    public ConfiguracaoLimiarRecorrencia configuracao(String empresaId) {
        exigirAdministradorDaEmpresa(empresaId);
        return configuracoes.consultar(empresaId).orElse(ConfiguracaoLimiarRecorrencia.PADRAO);
    }

    @Transactional
    public ConfiguracaoLimiarRecorrencia configurar(String empresaId, ConfiguracaoLimiarRecorrencia configuracao) {
        var usuarioId = escopo.exigirAdministracaoRecorrencia(empresaId);
        var salva = new ConfiguracaoLimiarRecorrencia(configuracao.minimoChamadas(), configuracao.custoCriacaoUsd(),
                configuracao.reducaoEsperadaPercentual(), true);
        configuracoes.salvar(empresaId, usuarioId, salva);
        return salva;
    }

    public Simulacao simular(String empresaId, YearMonth mes, int minimoChamadas) {
        exigirAdministradorDaEmpresa(empresaId);
        var periodo = periodo(mes, clock.instant());
        var inicio = LocalDateTime.ofInstant(periodo.inicioInclusivo(), ZoneOffset.UTC);
        var fim = LocalDateTime.ofInstant(periodo.fimExclusivo(), ZoneOffset.UTC);
        var grupos = historico.consultar(empresaId, inicio, fim).stream()
                .filter(ConsultarUsoRecorrente.Grupo::possuiContexto).filter(grupo -> grupo.chamadas() >= minimoChamadas).toList();
        var chamadas = grupos.stream().mapToLong(ConsultarUsoRecorrente.Grupo::chamadas).sum();
        var custo = historico.custoEstimado(empresaId, inicio, fim, minimoChamadas);
        return new Simulacao(periodo, minimoChamadas, grupos.size(), chamadas,
                custo.map(valor -> new CustoEstimado("DISPONIVEL", valor)).orElse(new CustoEstimado("INCONCLUSIVO", null)));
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

    private static Oportunidade detalhar(Contexto contexto, int minimo) {
        var resumo = contexto.resumo();
        return new Oportunidade(resumo.contextoId(), resumo.titulo(), resumo.chamadas(),
                new Evidencias(contexto.registros()),
                new Proposta("SKILL_CORPORATIVA",
                        "Confira com a equipe se os pedidos à IA servem para a mesma tarefa, usam informações "
                                + "parecidas e buscam o mesmo resultado. Se for o caso, teste um modelo de trabalho "
                                + "em poucos casos. Se forem tarefas diferentes ou ainda houver dúvidas, "
                                + "reúna exemplos e acompanhe o uso."),
                "Foram %d pedidos à IA no mesmo projeto e aplicativo neste mês. A análise considera grupos com %d pedidos ou mais."
                        .formatted(resumo.chamadas(), minimo),
                List.of("Entram na contagem os pedidos que deram certo e seguiram as regras da empresa.",
                        "Para saber se o modelo de trabalho ajuda, compare os resultados do teste antes de adotá-lo."));
    }

    public enum Estado { OPORTUNIDADE_DISPONIVEL, NENHUMA_OPORTUNIDADE, DADOS_INSUFICIENTES }

    public static final class Indisponivel extends RuntimeException {}

    public record Periodo(Instant inicioInclusivo, Instant fimExclusivo) {}
    public record Cobertura(long chamadasElegiveis, long chamadasContextualizadas) {}
    public record Resumo(String contextoId, String titulo, long chamadas) {}
    public record Evidencias(long registrosConsolidados) {}
    public record Proposta(String tipo, String acao) {}
    public record Oportunidade(String contextoId, String titulo, long chamadas, Evidencias evidencias,
                               Proposta proposta, String justificativa, List<String> limitacoes) {}
    public record Lista(String empresaId, Periodo periodo, String fonte, String versaoRegra, int minimoChamadas,
                        String origemLimiar, Estado estado, Cobertura cobertura, List<Resumo> oportunidades) {}
    public record Detalhe(String empresaId, Periodo periodo, String fonte, String versaoRegra, int minimoChamadas,
                           String origemLimiar, Cobertura cobertura, Oportunidade oportunidade) {}
    public record CustoEstimado(String estado, BigDecimal valorUsd) {}
    public record Simulacao(Periodo periodo, int minimoChamadas, int contextosAtivados, long chamadasEnvolvidas,
                            CustoEstimado custoEstimado) {}

    private record Contexto(Resumo resumo, long registros) {}
    private record Analise(Periodo periodo, ConfiguracaoLimiarRecorrencia configuracao, Estado estado,
                           Cobertura cobertura, List<Contexto> contextos) {}
}
