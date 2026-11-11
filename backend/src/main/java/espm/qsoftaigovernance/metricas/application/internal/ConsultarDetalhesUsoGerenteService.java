package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.spi.DetalhesUsoGerenteRepository;
import espm.qsoftaigovernance.metricas.application.spi.DetalhesUsoGerenteRepository.HoraUso;
import espm.qsoftaigovernance.metricas.application.spi.DetalhesUsoGerenteRepository.MesChamadas;
import espm.qsoftaigovernance.metricas.application.spi.DetalhesUsoGerenteRepository.UsoModelo;
import espm.qsoftaigovernance.metricas.application.spi.TokensForaPoliticaRepository;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
public class ConsultarDetalhesUsoGerenteService {

    private final EscopoEmpresaUseCase escopo;
    private final DetalhesUsoGerenteRepository detalhes;
    private final TokensForaPoliticaRepository politica;

    public ConsultarDetalhesUsoGerenteService(EscopoEmpresaUseCase escopo, DetalhesUsoGerenteRepository detalhes,
                                             TokensForaPoliticaRepository politica) {
        this.escopo = escopo;
        this.detalhes = detalhes;
        this.politica = politica;
    }

    public Resultado consultar(String empresaId, YearMonth inicio, YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(5).isBefore(fim)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        }
        var departamento = escopo.exigirConsultaMetricas(empresaId).departamentoPermitidoId();
        if (departamento == null) {
            throw new ConsultaMetricasSegurancaInvalidaException("Escopo gerencial indisponível.");
        }

        var inicioData = inicio.atDay(1).atStartOfDay();
        var fimData = fim.plusMonths(1).atDay(1).atStartOfDay();
        var porHora = detalhes.consultarPorHora(empresaId, departamento, inicioData, fimData);
        var modelos = detalhes.consultarModelos(empresaId, departamento, inicioData, fimData);
        var chamadas = detalhes.consultarChamadasMensais(empresaId, departamento, inicioData, fimData);
        var foraPolitica = consultarPolitica(empresaId, departamento, inicio, fim);

        return new Resultado(departamento, porHora, modelos, chamadas, foraPolitica);
    }

    private List<MesPolitica> consultarPolitica(String empresaId, String departamentoId,
                                               YearMonth inicio, YearMonth fim) {
        var meses = new ArrayList<MesPolitica>();
        for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            var resumo = politica.mensal(empresaId, mes.atDay(1).atStartOfDay(),
                    mes.plusMonths(1).atDay(1).atStartOfDay(), departamentoId, null);
            meses.add(new MesPolitica(mes.toString(), resumo.tokensFora(), resumo.chamadas(),
                    resumo.chamadasFora(), resumo.chamadas() == resumo.chamadasCobertas()));
        }
        return meses;
    }

    public record Resultado(String departamentoId, List<HoraUso> porHora, List<UsoModelo> modelos,
                            List<MesChamadas> chamadasMensais, List<MesPolitica> foraPolitica) {}

    public record MesPolitica(String mes, long tokensForaPolitica, long chamadas,
                              long chamadasForaPolitica, boolean classificacaoCompleta) {}
}
