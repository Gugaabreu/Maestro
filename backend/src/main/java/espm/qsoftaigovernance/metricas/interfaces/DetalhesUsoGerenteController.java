package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.metricas.application.internal.ConsultarDetalhesUsoGerenteService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/gerencia/detalhes-uso")
public class DetalhesUsoGerenteController {

    private final ConsultarDetalhesUsoGerenteService detalhes;

    public DetalhesUsoGerenteController(ConsultarDetalhesUsoGerenteService detalhes) {
        this.detalhes = detalhes;
    }

    @GetMapping
    public ResponseEntity<DetalhesUso> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        var resultado = detalhes.consultar(empresaId, inicio, fim);
        var porHora = resultado.porHora().stream()
                .map(hora -> new HoraUso(hora.dia(), hora.hora(), hora.tokens(), hora.registrosSemTokens())).toList();
        var modelos = resultado.modelos().stream()
                .map(modelo -> new UsoModelo(modelo.ferramentaId(), modelo.ferramentaNome(),
                        modelo.modeloId(), modelo.modeloNome(), modelo.chamadas())).toList();
        var chamadas = resultado.chamadasMensais().stream()
                .map(mes -> new MesChamadas(mes.mes(), mes.chamadas())).toList();
        var foraPolitica = resultado.foraPolitica().stream()
                .map(mes -> new MesPolitica(mes.mes(), mes.tokensForaPolitica(), mes.chamadas(),
                        mes.chamadasForaPolitica(), mes.classificacaoCompleta())).toList();

        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new DetalhesUso(resultado.departamentoId(), porHora, modelos, chamadas, foraPolitica));
    }

    public record DetalhesUso(String departamentoId, List<HoraUso> porHora, List<UsoModelo> modelos,
                             List<MesChamadas> chamadasMensais, List<MesPolitica> foraPolitica) {}

    public record HoraUso(LocalDate dia, int hora, Long tokens, long registrosSemTokens) {}

    public record UsoModelo(String ferramentaId, String ferramentaNome, String modeloId, String modeloNome, long chamadas) {}

    public record MesChamadas(String mes, long chamadas) {}

    public record MesPolitica(String mes, Long tokensForaPolitica, long chamadas, long chamadasForaPolitica,
                              boolean classificacaoCompleta) {}
}
