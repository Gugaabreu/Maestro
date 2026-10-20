package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.Cobertura;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.EvidenciaEventoSeguranca;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.EvidenciaUsoForaPolitica;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.MetricaEventosSeguranca;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.MetricaUsoForaPolitica;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.StatusCalculo;
import espm.qsoftaigovernance.metricas.application.spi.MetricasSegurancaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

@Service
public class ConsultarMetricasSegurancaService implements ConsultarMetricasSegurancaUseCase {

    static final String FORMULA_VERSION = "1.0-rc2";
    static final String REGRA_MET09 = "APPROVAL_COMPANY_TOOL_DATE_DEPARTMENT_DENY_BY_DEFAULT";
    static final String REGRA_MET10 = "COUNT_DISTINCT_EVENT_ID_PER_10000_REQUESTS";
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal DEZ_MIL = BigDecimal.valueOf(10_000);
    private static final int ESCALA = 8;

    private final MetricasSegurancaRepository repository;

    public ConsultarMetricasSegurancaService(MetricasSegurancaRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    @Transactional(readOnly = true)
    public ResultadoMetricasSeguranca consultar(String empresaId, ConsultaMetricasSeguranca consulta) {
        validar(empresaId, consulta);
        var usos = repository.classificarUso(empresaId, consulta);
        var eventos = repository.agruparEventos(empresaId, consulta);
        var existemEventosSemDepartamento = repository.existemEventosSemDepartamento(empresaId, consulta);

        var chamadasTotais = usos.stream().mapToLong(MetricasSegurancaRepository.UsoClassificado::chamadas).sum();
        var chamadasForaPolitica = usos.stream()
                .filter(uso -> !"PERMITIDO".equals(uso.regraAplicada()))
                .mapToLong(MetricasSegurancaRepository.UsoClassificado::chamadas)
                .sum();
        var chamadasCobertas = usos.stream()
                .filter(MetricasSegurancaRepository.UsoClassificado::dadosObrigatoriosPresentes)
                .mapToLong(MetricasSegurancaRepository.UsoClassificado::chamadas)
                .sum();
        var totalEventos = eventos.stream().mapToLong(MetricasSegurancaRepository.EventosAgrupados::eventos).sum();
        var met10Disponivel = chamadasTotais > 0 && !existemEventosSemDepartamento;

        var met09 = new MetricaUsoForaPolitica(
                "MET-09", REGRA_MET09, chamadasTotais, chamadasForaPolitica,
                percentual(chamadasForaPolitica, chamadasTotais), "PERCENTUAL_E_CHAMADAS",
                status(chamadasTotais), cobertura(chamadasTotais, chamadasCobertas,
                "Cobertura das aprovações e dos departamentos permitidos."),
                usos.stream().map(uso -> new EvidenciaUsoForaPolitica(
                        uso.ferramentaId(), uso.departamentoId(), uso.regraAplicada(), uso.chamadas(),
                        "PERMITIDO".equals(uso.regraAplicada()) ? 0 : uso.chamadas()
                )).toList()
        );
        var met10 = new MetricaEventosSeguranca(
                "MET-10", REGRA_MET10, totalEventos, chamadasTotais,
                met10Disponivel ? porDezMil(totalEventos, chamadasTotais) : null,
                "EVENTOS_POR_10000_CHAMADAS",
                met10Disponivel ? StatusCalculo.DISPONIVEL : StatusCalculo.INDISPONIVEL,
                coberturaEventos(totalEventos, existemEventosSemDepartamento, chamadasTotais),
                eventos.stream().map(evento -> new EvidenciaEventoSeguranca(
                        evento.ferramentaId(), evento.politicaId(), evento.tipoEvento(),
                        evento.severidade(), evento.eventos()
                )).toList()
        );
        return new ResultadoMetricasSeguranca(
                FORMULA_VERSION, consulta.inicioInclusivo(), consulta.fimExclusivo(), met09, met10
        );
    }

    private static void validar(String empresaId, ConsultaMetricasSeguranca consulta) {
        if (!FormatoIdentificador.valido(empresaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("O tenant é obrigatório e deve possuir formato válido.");
        }
        if (consulta == null || consulta.inicioInclusivo() == null || consulta.fimExclusivo() == null
                || !consulta.inicioInclusivo().isBefore(consulta.fimExclusivo())) {
            throw new ConsultaMetricasSegurancaInvalidaException("O período deve possuir início anterior ao fim.");
        }
        validarFiltro(consulta.ferramentaId(), "ferramenta");
        validarFiltro(consulta.departamentoId(), "departamento");
        validarFiltro(consulta.funcionarioId(), "funcionario");
    }

    private static void validarFiltro(String valor, String nome) {
        if (valor != null && !FormatoIdentificador.valido(valor, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException(
                    "O filtro de " + nome + " deve possuir formato válido."
            );
        }
    }

    private static StatusCalculo status(long denominador) {
        return denominador == 0 ? StatusCalculo.INDISPONIVEL : StatusCalculo.DISPONIVEL;
    }

    private static BigDecimal percentual(long numerador, long denominador) {
        return calcularTaxa(numerador, denominador, CEM);
    }

    private static BigDecimal porDezMil(long numerador, long denominador) {
        return calcularTaxa(numerador, denominador, DEZ_MIL);
    }

    private static BigDecimal calcularTaxa(long numerador, long denominador, BigDecimal fator) {
        if (denominador == 0) return null;
        return BigDecimal.valueOf(numerador).multiply(fator)
                .divide(BigDecimal.valueOf(denominador), ESCALA, RoundingMode.HALF_UP);
    }

    private static Cobertura cobertura(long total, long coberto, String observacao) {
        return new Cobertura(total, coberto, percentual(coberto, total), total > 0 && total == coberto, observacao);
    }

    private static Cobertura coberturaEventos(long eventosAtribuidos, boolean fonteDepartamentalIncompleta,
                                               long chamadas) {
        if (fonteDepartamentalIncompleta) {
            return new Cobertura(eventosAtribuidos, eventosAtribuidos, null, false,
                    "A fonte contém eventos sem atribuição departamental; o recorte é inconclusivo.");
        }
        if (chamadas == 0) {
            return new Cobertura(eventosAtribuidos, eventosAtribuidos, null, false,
                    "Não há chamadas no período para calcular eventos por 10.000 chamadas.");
        }
        return new Cobertura(eventosAtribuidos, eventosAtribuidos, CEM, true,
                "Eventos preservados individualmente por event_id; não representam incidentes.");
    }
}
