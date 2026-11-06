package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeDuplicadaException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInelegivelException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeNaoEncontradaException;
import espm.qsoftaigovernance.governanca.application.RegistrarUtilidadeConsumoIaUseCase;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UtilidadeConsumoIaControllerTests {
    private final RegistrarUtilidadeConsumoIaUseCase useCase = mock(RegistrarUtilidadeConsumoIaUseCase.class);
    private MockMvc http;

    @BeforeEach
    void preparar() {
        var jsonBuilder = JsonMapper.builder();
        new ConsumoIaJsonConfiguration().rejeitarCoercoesPerigosas().customize(jsonBuilder);
        http = MockMvcBuilders.standaloneSetup(new UtilidadeConsumoIaController(useCase))
                .setMessageConverters(new JacksonJsonHttpMessageConverter(jsonBuilder.build()))
                .setControllerAdvice(new UtilidadeConsumoIaExceptionHandler(), new HttpExceptionHandler()).build();
    }

    @Test
    void criaAvaliacaoUmaUnicaVez() throws Exception {
        when(useCase.registrar("U-1", 4)).thenReturn(new RegistrarUtilidadeConsumoIaUseCase.AvaliacaoUtilidade(
                "U-1", 4, LocalDateTime.of(2026, 11, 6, 12, 0)));
        http.perform(post("/api/v1/consumos-ia/U-1/utilidade")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":4}"))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.usageId").value("U-1")).andExpect(jsonPath("$.nota").value(4));
    }

    @Test
    void rejeitaNotaAusenteOuForaDaEscala() throws Exception {
        http.perform(post("/api/v1/consumos-ia/U-1/utilidade")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/v1/consumos-ia/U-1/utilidade")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":6}"))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/v1/consumos-ia/U-1/utilidade")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":2.5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void naoExpoeOperacaoDeAtualizacao() throws Exception {
        http.perform(put("/api/v1/consumos-ia/U-1/utilidade")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":5}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void traduzEscopoSeguroDuplicidadeEInelegibilidade() throws Exception {
        when(useCase.registrar(anyString(), anyInt()))
                .thenThrow(new AcessoEmpresaNegadoException())
                .thenThrow(new AvaliacaoUtilidadeNaoEncontradaException())
                .thenThrow(new AvaliacaoUtilidadeDuplicadaException(new IllegalStateException()))
                .thenThrow(new AvaliacaoUtilidadeInelegivelException());

        executarEEsperar("U-1", 403);
        executarEEsperar("U-2", 404);
        executarEEsperar("U-3", 409);
        executarEEsperar("U-4", 422);
    }

    private void executarEEsperar(String id, int statusEsperado) throws Exception {
        http.perform(post("/api/v1/consumos-ia/{id}/utilidade", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nota\":4}"))
                .andExpect(status().is(statusEsperado));
    }
}
