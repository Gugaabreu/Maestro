package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking.Colaborador;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking.EstadoDados;
import espm.qsoftaigovernance.metricas.application.spi.PesosRankingRepository;
import espm.qsoftaigovernance.metricas.application.spi.RankingMetricasRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.BiConsumer;

/** Calcula o ranking exclusivamente no backend, sem expor dados de uso brutos. */
@Service
public class RankingMetricasService implements RankingMetricasUseCase {
    private static final String VERSAO_FORMULA = "ranking-v2-zscore-1";
    private static final int ESCALA = 8;
    private final RankingMetricasRepository metricas;
    private final PesosRankingRepository pesos;
    private final EscopoEmpresaUseCase escopo;

    public RankingMetricasService(
            RankingMetricasRepository metricas,
            PesosRankingRepository pesos,
            EscopoEmpresaUseCase escopo
    ) {
        this.metricas = metricas;
        this.pesos = pesos;
        this.escopo = escopo;
    }

    @Override
    public PesosRanking consultarPesos(String empresaId) {
        var contexto = escopo.exigirConsultaRanking(empresaId, null);
        exigirPerfilPermitido(contexto);
        return pesos.consultar(empresaId).orElse(PesosRanking.PADRAO);
    }

    @Override
    @Transactional
    public PesosRanking salvarPesos(String empresaId, PesosRanking pesosSolicitados) {
        if (pesosSolicitados == null) throw new RankingInvalidoException("Os pesos do ranking são obrigatórios.");
        escopo.exigirAdministracaoRanking(empresaId);
        var configurados = pesosSolicitados.configurados();
        pesos.salvar(empresaId, configurados);
        return configurados;
    }

    @Override
    public ResultadoRanking consultarRanking(String empresaId, ConsultaRanking consultaSolicitada) {
        validarConsulta(consultaSolicitada);
        var contexto = escopo.exigirConsultaRanking(empresaId, consultaSolicitada.departamentoId());
        exigirPerfilPermitido(contexto);
        if (contexto.departamentoId() == null) {
            throw new RankingInvalidoException("O departamento é obrigatório para calcular o ranking.");
        }
        var consultaEfetiva = new ConsultaRanking(
                consultaSolicitada.inicioInclusivo(), consultaSolicitada.fimExclusivo(), contexto.departamentoId()
        );
        var pesosEfetivos = pesos.consultar(empresaId).orElse(PesosRanking.PADRAO);
        var classificacao = classificar(metricas.listar(empresaId, consultaEfetiva), pesosEfetivos);
        return new ResultadoRanking(VERSAO_FORMULA, consultaEfetiva.inicioInclusivo(), consultaEfetiva.fimExclusivo(),
                pesosEfetivos, quantidadePosicoes(classificacao.elegiveis().size()), classificacao.colaboradores());
    }

    @Override
    public boolean colaboradorEstaNoTop(String empresaId, String funcionarioId, ConsultaRanking consulta) {
        validarConsulta(consulta);
        var contexto = escopo.exigirAvaliacaoUtilidade();
        if (!contexto.empresaId().equals(empresaId) || !contexto.colaboradorId().equals(funcionarioId)) {
            throw new AcessoEmpresaNegadoException();
        }
        var departamento = metricas.departamentoDoColaborador(empresaId, funcionarioId);
        if (departamento.isEmpty()) return false;
        var consultaPessoal = new ConsultaRanking(consulta.inicioInclusivo(), consulta.fimExclusivo(), departamento.get());
        var pesosEfetivos = pesos.consultar(empresaId).orElse(PesosRanking.PADRAO);
        return classificar(metricas.listar(empresaId, consultaPessoal), pesosEfetivos).colaboradores().stream()
                .anyMatch(item -> item.funcionarioId().equals(funcionarioId) && item.dentroDoTop());
    }

    private static void validarConsulta(ConsultaRanking consulta) {
        if (consulta == null || consulta.inicioInclusivo() == null || consulta.fimExclusivo() == null
                || !consulta.inicioInclusivo().isBefore(consulta.fimExclusivo())) {
            throw new RankingInvalidoException("Informe início e fim do período, com início anterior ao fim.");
        }
    }

    private static void exigirPerfilPermitido(EscopoEmpresaUseCase.ContextoMetricas contexto) {
        if (contexto.usuarioIdAuditoria() != null) throw new AcessoEmpresaNegadoException();
    }

    private static Classificacao classificar(
            List<RankingMetricasRepository.MetricasColaborador> itens, PesosRanking pesos
    ) {
        var elegiveis = itens.stream().filter(RankingMetricasService::elegivel)
                .map(Candidato::novo).toList();
        normalizar(elegiveis, Candidato::met03, Candidato::met03Normalizado, true);
        normalizar(elegiveis, Candidato::met04, Candidato::met04Normalizado, false);
        normalizar(elegiveis, Candidato::met09, Candidato::met09Normalizado, true);
        elegiveis.forEach(candidato -> candidato.calcularPontuacao(pesos));
        var ordenados = elegiveis.stream().sorted(Comparator.comparing(Candidato::pontuacao).reversed()
                .thenComparing(Candidato::funcionarioId)).toList();
        var quantidadeTop = quantidadePosicoes(ordenados.size());
        var resposta = new ArrayList<Colaborador>();
        var pontuacaoCorte = quantidadeTop == 0 ? BigDecimal.ZERO : ordenados.get(quantidadeTop - 1).pontuacao();
        BigDecimal pontuacaoAnterior = null;
        int posicaoAtual = 0;
        for (int indice = 0; indice < ordenados.size(); indice++) {
            var candidato = ordenados.get(indice);
            if (pontuacaoAnterior == null || candidato.pontuacao().compareTo(pontuacaoAnterior) != 0) {
                posicaoAtual = indice + 1;
            }
            resposta.add(candidato.resposta(posicaoAtual,
                    quantidadeTop > 0 && candidato.pontuacao().compareTo(pontuacaoCorte) >= 0));
            pontuacaoAnterior = candidato.pontuacao();
        }
        itens.stream().filter(item -> !elegivel(item)).sorted(Comparator.comparing(RankingMetricasRepository.MetricasColaborador::funcionarioId))
                .map(RankingMetricasService::inelegivel).forEach(resposta::add);
        return new Classificacao(ordenados, resposta);
    }

    private static boolean elegivel(RankingMetricasRepository.MetricasColaborador item) {
        return item.met03() != null && item.met03Completa()
                && item.met04() != null && item.met04Completa()
                && item.met09() != null && item.met09Completa();
    }

    private static Colaborador inelegivel(RankingMetricasRepository.MetricasColaborador item) {
        var pendentes = new ArrayList<String>();
        if (item.met03() == null || !item.met03Completa()) pendentes.add("MET-03");
        if (item.met04() == null || !item.met04Completa()) pendentes.add("MET-04");
        if (item.met09() == null || !item.met09Completa()) pendentes.add("MET-09");
        return new Colaborador(item.funcionarioId(), item.nome(), null, false, null,
                EstadoDados.INELEGIVEL_DADOS_INSUFICIENTES, pendentes);
    }

    private static void normalizar(List<Candidato> itens, Function<Candidato, BigDecimal> valor,
                                   BiConsumer<Candidato, BigDecimal> destino, boolean inverter) {
        if (itens.isEmpty()) return;
        var media = itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(itens.size()), ESCALA + 4, RoundingMode.HALF_UP);
        var variancia = itens.stream().map(valor)
                .map(item -> item.subtract(media).pow(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(itens.size()), ESCALA + 4, RoundingMode.HALF_UP);
        var desvioPadrao = variancia.sqrt(new MathContext(ESCALA + 4, RoundingMode.HALF_UP));
        for (var item : itens) {
            var resultado = desvioPadrao.signum() == 0 ? BigDecimal.ZERO
                    : item.normalizar(valor.apply(item), media, desvioPadrao, inverter);
            destino.accept(item, resultado);
        }
    }

    private static int quantidadePosicoes(int elegiveis) {
        if (elegiveis == 0) return 0;
        if (elegiveis <= 5) return 1;
        if (elegiveis <= 10) return 2;
        if (elegiveis <= 19) return 3;
        return 4 + (elegiveis - 20) / 20;
    }

    private record Classificacao(List<Candidato> elegiveis, List<Colaborador> colaboradores) { }

    private static final class Candidato {
        private final RankingMetricasRepository.MetricasColaborador origem;
        private BigDecimal met03Normalizado;
        private BigDecimal met04Normalizado;
        private BigDecimal met09Normalizado;
        private BigDecimal pontuacao;

        private Candidato(RankingMetricasRepository.MetricasColaborador origem) { this.origem = origem; }

        static Candidato novo(RankingMetricasRepository.MetricasColaborador origem) { return new Candidato(origem); }

        String funcionarioId() { return origem.funcionarioId(); }
        BigDecimal met03() { return origem.met03(); }
        BigDecimal met04() { return origem.met04(); }
        BigDecimal met09() { return origem.met09(); }
        BigDecimal pontuacao() { return pontuacao; }
        void met03Normalizado(BigDecimal valor) { met03Normalizado = valor; }
        void met04Normalizado(BigDecimal valor) { met04Normalizado = valor; }
        void met09Normalizado(BigDecimal valor) { met09Normalizado = valor; }

        BigDecimal normalizar(BigDecimal valor, BigDecimal media, BigDecimal desvioPadrao, boolean inverter) {
            var zScore = valor.subtract(media).divide(desvioPadrao, ESCALA, RoundingMode.HALF_UP);
            return inverter ? zScore.negate() : zScore;
        }

        void calcularPontuacao(PesosRanking pesos) {
            var somaPesos = BigDecimal.valueOf(pesos.met03() + pesos.met04() + pesos.met09());
            pontuacao = met03Normalizado.multiply(BigDecimal.valueOf(pesos.met03()))
                    .add(met04Normalizado.multiply(BigDecimal.valueOf(pesos.met04())))
                    .add(met09Normalizado.multiply(BigDecimal.valueOf(pesos.met09())))
                    .divide(somaPesos, ESCALA, RoundingMode.HALF_UP);
        }

        Colaborador resposta(int posicao, boolean dentroDoTop) {
            return new Colaborador(funcionarioId(), origem.nome(), posicao, dentroDoTop, pontuacao,
                    EstadoDados.ELEGIVEL, List.of());
        }
    }
}
