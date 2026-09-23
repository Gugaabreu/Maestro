package espm.qsoftaigovernance.ingestao.interfaces;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.AnalisarArquivoCommand;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.internal.RegistrarTentativaImportacaoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.time.Instant;

import static espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.DUPLICADO;
import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.REQUISICAO_INVALIDA;

/** Contrato HTTP autenticado do fluxo de importação com preview. */
@RestController
@RequestMapping("/api/v1/importacoes")
public class ImportacaoController {

    private final FluxoImportacaoUseCase fluxo;
    private final EscopoEmpresaUseCase escopoEmpresa;
    private final HistoricoImportacaoUseCase historico;
    private final RegistrarTentativaImportacaoService registrarTentativa;

    public ImportacaoController(FluxoImportacaoUseCase fluxo, EscopoEmpresaUseCase escopoEmpresa,
                                HistoricoImportacaoUseCase historico,
                                RegistrarTentativaImportacaoService registrarTentativa) {
        this.fluxo = fluxo;
        this.escopoEmpresa = escopoEmpresa;
        this.historico = historico;
        this.registrarTentativa = registrarTentativa;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.LoteResponse> analisar(
            @RequestParam("empresaId") String empresaId,
            @RequestParam(value = "loteAnteriorId", required = false) String loteAnteriorId,
            @RequestPart("arquivo") MultipartFile arquivo,
            JwtAuthenticationToken autenticacao,
            HttpServletRequest requisicao,
            HttpServletResponse resposta
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        var tentativaId = (String) requisicao.getAttribute(TentativaImportacaoFilter.ATRIBUTO_ID);
        if (tentativaId == null) {
            tentativaId = historico.iniciar(empresaId, autenticacao.getToken().getSubject(),
                    arquivo.getOriginalFilename());
        }
        resposta.setHeader("X-Import-Attempt-Id", tentativaId);
        FluxoImportacaoUseCase.Lote lote;
        try {
            historico.identificarArquivo(tentativaId, arquivo.getOriginalFilename());
            var comando = new AnalisarArquivoCommand(
                    empresaId, autenticacao.getToken().getSubject(), arquivo.getOriginalFilename(), conteudo(arquivo),
                    loteAnteriorId
            );
            // Espera qualquer heartbeat em curso antes de abrir a transação que bloqueará a tentativa.
            historico.pararAcompanhamento(tentativaId);
            lote = registrarTentativa.analisar(tentativaId, comando);
        } catch (ImportacaoException exception) {
            historico.falhar(tentativaId, exception.tipo().name());
            throw exception;
        } catch (RuntimeException exception) {
            historico.falhar(tentativaId, "ERRO_INTERNO");
            throw exception;
        }
        if (lote.status() == DUPLICADO) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ImportacaoHttpDto.lote(lote));
        }
        var localizacao = UriComponentsBuilder.fromPath("/api/v1/importacoes/{loteId}")
                .queryParam("empresaId", empresaId).buildAndExpand(lote.id()).encode().toUri();
        return ResponseEntity.created(localizacao)
                .cacheControl(CacheControl.noStore()).body(ImportacaoHttpDto.lote(lote));
    }

    @GetMapping(value = "/{loteId}/preview", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.PreviewResponse> preview(
            @PathVariable String loteId,
            @RequestParam String empresaId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ImportacaoHttpDto.preview(fluxo.consultarPreview(empresaId, loteId, pagina, tamanho)));
    }

    @PostMapping(value = "/{loteId}/confirmacao", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.LoteResponse> confirmar(
            @PathVariable String loteId, @RequestParam String empresaId
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        var lote = fluxo.confirmar(empresaId, loteId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ImportacaoHttpDto.lote(lote));
    }

    @PostMapping(value = "/{loteId}/cancelamento", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.LoteResponse> cancelar(
            @PathVariable String loteId, @RequestParam String empresaId
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        var lote = fluxo.cancelar(empresaId, loteId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ImportacaoHttpDto.lote(lote));
    }

    @GetMapping(value = "/{loteId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.LoteResponse> consultar(
            @PathVariable String loteId, @RequestParam String empresaId
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ImportacaoHttpDto.lote(fluxo.consultar(empresaId, loteId)));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImportacaoHttpDto.PaginaLotesResponse> historico(
            @RequestParam String empresaId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho
    ) {
        escopoEmpresa.exigirAcesso(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ImportacaoHttpDto.pagina(fluxo.consultarHistorico(empresaId, pagina, tamanho)));
    }

    @GetMapping(value = "/tentativas", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<HistoricoImportacaoUseCase.PaginaTentativas> tentativas(
            @RequestParam String empresaId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho
    ) {
        validarEmpresaId(empresaId);
        escopoEmpresa.exigirAcesso(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(historico.consultar(empresaId, pagina, tamanho));
    }

    @GetMapping(value = "/relatorio", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<HistoricoImportacaoUseCase.Relatorio> relatorio(
            @RequestParam String empresaId,
            @RequestParam Instant inicio,
            @RequestParam Instant fim
    ) {
        validarEmpresaId(empresaId);
        escopoEmpresa.exigirAcesso(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(historico.relatorio(empresaId, inicio, fim));
    }

    private static void validarEmpresaId(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O parâmetro empresaId é inválido.");
        }
    }

    private static byte[] conteudo(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException exception) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "Não foi possível ler o arquivo enviado.");
        }
    }
}
