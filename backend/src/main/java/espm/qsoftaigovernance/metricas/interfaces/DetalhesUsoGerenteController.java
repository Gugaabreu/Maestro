package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.spi.TokensForaPoliticaRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/gerencia/detalhes-uso")
public class DetalhesUsoGerenteController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;
    private final TokensForaPoliticaRepository politica;

    public DetalhesUsoGerenteController(JdbcClient jdbc, EscopoEmpresaUseCase escopo,
            TokensForaPoliticaRepository politica) {
        this.jdbc = jdbc; this.escopo = escopo; this.politica = politica;
    }

    @GetMapping
    public ResponseEntity<DetalhesUso> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(5).isBefore(fim))
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        var contexto = escopo.exigirConsultaMetricas(empresaId);
        var departamento = contexto.departamentoPermitidoId();
        if (departamento == null) throw new ConsultaMetricasSegurancaInvalidaException("Escopo gerencial indisponível.");
        var inicioData = inicio.atDay(1).atStartOfDay();
        var fimData = fim.plusMonths(1).atDay(1).atStartOfDay();
        var hourly = jdbc.sql("""
                SELECT CAST(occurred_at AS DATE) dia, CAST(EXTRACT(HOUR FROM occurred_at) AS INTEGER) hora,
                       COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL) sem_tokens,
                       CASE WHEN COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL)=0
                            THEN SUM(input_tokens + output_tokens) ELSE NULL END tokens
                FROM ai_usage_logs WHERE company_id=:empresa AND department_id=:departamento
                  AND occurred_at>=:inicio AND occurred_at<:fim
                GROUP BY dia,hora ORDER BY dia,hora
                """).param("empresa", empresaId).param("departamento", departamento)
                .param("inicio", inicioData).param("fim", fimData)
                .query((rs,n) -> {
                    var tokens = rs.getBigDecimal("tokens");
                    return new HoraUso(rs.getObject("dia", LocalDate.class), rs.getInt("hora"),
                            tokens == null ? null : tokens.longValueExact(), rs.getLong("sem_tokens"));
                }).list();
        var models = jdbc.sql("""
                SELECT t.ai_tool_id,t.tool_name,m.model_id,m.model_name,SUM(u.request_count) chamadas
                FROM ai_usage_logs u JOIN ai_tools t ON t.ai_tool_id=u.ai_tool_id
                JOIN ai_models m ON m.ai_tool_id=u.ai_tool_id AND m.model_id=u.model_id
                WHERE u.company_id=:empresa AND u.department_id=:departamento
                  AND u.occurred_at>=:inicio AND u.occurred_at<:fim
                GROUP BY t.ai_tool_id,t.tool_name,m.model_id,m.model_name ORDER BY chamadas DESC
                """).param("empresa", empresaId).param("departamento", departamento)
                .param("inicio", inicioData).param("fim", fimData)
                .query((rs,n) -> new UsoModelo(rs.getString("ai_tool_id"),rs.getString("tool_name"),
                    rs.getString("model_id"),rs.getString("model_name"),rs.getLong("chamadas"))).list();
        var calls = jdbc.sql("""
                SELECT CAST(EXTRACT(YEAR FROM occurred_at) AS INTEGER) AS ano,
                       CAST(EXTRACT(MONTH FROM occurred_at) AS INTEGER) AS mes,
                       COALESCE(SUM(request_count), 0) AS chamadas
                FROM ai_usage_logs
                WHERE company_id = :empresa AND department_id = :departamento
                  AND occurred_at >= :inicio AND occurred_at < :fim
                GROUP BY ano, mes
                ORDER BY ano, mes
                """).param("empresa", empresaId).param("departamento", departamento)
                .param("inicio", inicioData).param("fim", fimData)
                .query((rs,n) -> new MesChamadas(
                        YearMonth.of(rs.getInt("ano"), rs.getInt("mes")).toString(), rs.getLong("chamadas")))
                .list();
        var policy = new ArrayList<MesPolitica>();
        for(var month=inicio; !month.isAfter(fim); month=month.plusMonths(1)) {
            var result=politica.mensal(empresaId,month.atDay(1).atStartOfDay(),
                    month.plusMonths(1).atDay(1).atStartOfDay(),departamento,null);
            policy.add(new MesPolitica(month.toString(),result.tokensFora(),result.chamadas(),
                    result.chamadasFora(),result.chamadas()==result.chamadasCobertas()));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new DetalhesUso(departamento,List.copyOf(hourly),List.copyOf(models),List.copyOf(calls),List.copyOf(policy)));
    }
    public record DetalhesUso(String departamentoId,List<HoraUso> porHora,List<UsoModelo> modelos,
            List<MesChamadas> chamadasMensais,List<MesPolitica> foraPolitica) {}
    public record HoraUso(LocalDate dia,int hora,Long tokens,long registrosSemTokens) {}
    public record UsoModelo(String ferramentaId,String ferramentaNome,String modeloId,String modeloNome,long chamadas) {}
    public record MesChamadas(String mes,long chamadas) {}
    public record MesPolitica(String mes,Long tokensForaPolitica,long chamadas,long chamadasForaPolitica,boolean classificacaoCompleta) {}
}
