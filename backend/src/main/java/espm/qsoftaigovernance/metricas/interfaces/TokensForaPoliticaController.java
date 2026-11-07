package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.spi.TokensForaPoliticaRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/tokens-fora-politica")
public class TokensForaPoliticaController {
    private final TokensForaPoliticaRepository repository;
    private final EscopoEmpresaUseCase escopo;

    public TokensForaPoliticaController(TokensForaPoliticaRepository repository, EscopoEmpresaUseCase escopo) {
        this.repository = repository;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<MesTokens>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim,
            @RequestParam(required = false) String departamentoId,
            @RequestParam(required = false) String ferramentaId) {
        validarConsulta(empresaId, inicio, fim, departamentoId, ferramentaId);
        escopo.exigirConsultaMetricas(empresaId, departamentoId);
        var resultado = new ArrayList<MesTokens>();
        for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            var resumo = repository.mensal(empresaId, mes.atDay(1).atStartOfDay(),
                    mes.plusMonths(1).atDay(1).atStartOfDay(), departamentoId, ferramentaId);
            var valor = resumo.chamadas() == 0 || resumo.chamadasForaSemTokens() > 0
                    ? null : resumo.tokensFora();
            resultado.add(new MesTokens(mes.toString(), valor, resumo.chamadas(), resumo.chamadasFora(),
                    resumo.chamadas() > 0 && resumo.chamadas() == resumo.chamadasCobertas()));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    private static void validarConsulta(String empresaId, YearMonth inicio, YearMonth fim,
                                        String departamentoId, String ferramentaId) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim)
                || inicio.plusMonths(11).isBefore(fim)
                || departamentoId != null && !FormatoIdentificador.valido(departamentoId, 64)
                || ferramentaId != null && !FormatoIdentificador.valido(ferramentaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa, período ou filtro inválido.");
        }
    }

    public record MesTokens(String mes, Long tokensForaPolitica, long chamadas,
                            long chamadasForaPolitica, boolean classificacaoCompleta) { }
}
