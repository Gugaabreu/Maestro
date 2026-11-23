package espm.qsoftaigovernance.dashboards.interfaces;

import com.fasterxml.jackson.annotation.JsonInclude;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase.Guia;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/perfil-uso")
public class PerfilUsoGuiaController {
    private final PerfilUsoGuiaUseCase guia;
    private final Clock clock;

    public PerfilUsoGuiaController(PerfilUsoGuiaUseCase guia, Clock clock) {
        this.guia = guia;
        this.clock = clock;
    }

    @GetMapping("/guia")
    public ResponseEntity<GuiaResposta> consultarGuia(@PathVariable String empresaId,
            @RequestParam MultiValueMap<String, String> parametros) {
        validarEmpresa(empresaId);
        var periodo = periodo(parametros);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(GuiaResposta.de(guia.consultarPessoal(empresaId, periodo)));
    }

    private LocalDate periodo(MultiValueMap<String, String> parametros) {
        var valores = parametros.get("period");
        if (parametros.isEmpty()) return YearMonth.from(LocalDate.now(clock)).minusMonths(1).atDay(1);
        if (parametros.size() != 1 || valores == null || valores.size() != 1
                || !valores.getFirst().matches("[0-9]{4}-(0[1-9]|1[0-2])-01")) {
            throw new IllegalArgumentException("Período inválido.");
        }
        var data = LocalDate.parse(valores.getFirst());
        if (data.getYear() == 0 || !data.isBefore(LocalDate.now(clock).withDayOfMonth(1))) {
            throw new IllegalArgumentException("Selecione um mês completo anterior ao atual.");
        }
        return data;
    }

    private static void validarEmpresa(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) throw new IllegalArgumentException("Empresa inválida.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO", "A consulta não é permitida para esta identidade.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail entradaInvalida(IllegalArgumentException erro) {
        return problema(HttpStatus.BAD_REQUEST, "CONSULTA_INVALIDA", erro.getMessage());
    }

    private static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var problem = ProblemDetail.forStatusAndDetail(status, detalhe);
        problem.setProperty("codigo", codigo);
        return problem;
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GuiaResposta(LocalDate period, String profileStatus, String profileId, String profileName,
            String modelVersion, String previousProfileId, String comparisonStatus, List<SugestaoResposta> suggestions) {
        static GuiaResposta de(Guia item) {
            return new GuiaResposta(item.periodo(), item.statusPerfil(), item.profileId(), item.profileName(),
                    item.modelVersion(), item.previousProfileId(), item.estadoComparacao(),
                    item.sugestoes().stream().map(SugestaoResposta::de).toList());
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SugestaoResposta(String lessonCode, String title, String rationale, String source, String base,
            String rule, @JsonInclude(JsonInclude.Include.NON_NULL) String evidence) {
        static SugestaoResposta de(PerfilUsoGuiaUseCase.Sugestao item) {
            return new SugestaoResposta(item.codigoLicao(), item.titulo(), item.justificativa(),
                    item.origem().name(), item.base().name(), item.regra(), item.evidencia());
        }
    }

}
