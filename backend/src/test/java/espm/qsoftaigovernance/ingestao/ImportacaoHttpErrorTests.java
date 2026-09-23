package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.governanca.interfaces.HttpExceptionHandler;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.internal.RegistrarTentativaImportacaoService;
import espm.qsoftaigovernance.ingestao.interfaces.ImportacaoController;
import espm.qsoftaigovernance.ingestao.interfaces.ImportacaoExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ImportacaoHttpErrorTests {

    @Test
    void falhaInesperadaSegueContratoSemExporDetalhesInternos() throws Exception {
        var fluxo = mock(FluxoImportacaoUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var historico = mock(HistoricoImportacaoUseCase.class);
        when(fluxo.consultar("EMPRESA-1", "00000000-0000-0000-0000-000000000001"))
                .thenThrow(new IllegalStateException("SEGREDO_INTERNO SELECT * FROM credenciais"));
        MockMvc http = MockMvcBuilders
                .standaloneSetup(new ImportacaoController(fluxo, escopo, historico,
                        mock(RegistrarTentativaImportacaoService.class)))
                .setControllerAdvice(new ImportacaoExceptionHandler(), new HttpExceptionHandler())
                .build();

        http.perform(get("/api/v1/importacoes/{loteId}", "00000000-0000-0000-0000-000000000001")
                        .param("empresaId", "EMPRESA-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("ERRO_INTERNO"))
                .andExpect(jsonPath("$.detail").value(
                        "Não foi possível concluir a operação."))
                .andExpect(content().string(not(containsString("SEGREDO_INTERNO"))))
                .andExpect(content().string(not(containsString("SELECT *"))))
                .andExpect(content().string(not(containsString("stackTrace"))));
    }
}
