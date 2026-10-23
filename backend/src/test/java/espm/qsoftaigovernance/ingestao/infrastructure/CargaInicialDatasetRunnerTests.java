package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CargaInicialDatasetRunnerTests {

    @TempDir
    Path diretorio;

    @Test
    void executaComConfirmacaoEGravaRelatorioSanitizado() throws Exception {
        var carga = mock(CargaInicialDatasetUseCase.class);
        var resultado = resultado("SUCCESS", null);
        when(carga.executar(any())).thenReturn(resultado);
        var relatorio = diretorio.resolve("evidencias/relatorio.json");
        var runner = new CargaInicialDatasetRunner(carga, JsonMapper.builder().build(), diretorio.toString(),
                relatorio.toString(), "C01", "admin", "CARREGAR_DADOS_SINTETICOS_C01");

        runner.run(mock(ApplicationArguments.class));

        assertThat(Files.readString(relatorio)).contains(resultado.execucaoId().toString(), "SUCCESS", "C01");
        verify(carga).executar(new CargaInicialDatasetUseCase.Comando(
                diretorio.toAbsolutePath().normalize(), "C01", "admin"));
    }

    @Test
    void bloqueiaSemConfirmacaoOperacionalAntesDeAcessarDados() {
        var carga = mock(CargaInicialDatasetUseCase.class);
        var runner = new CargaInicialDatasetRunner(carga, JsonMapper.builder().build(), "", "relatorio.json",
                "C01", "admin", "");

        assertThatThrownBy(() -> runner.run(mock(ApplicationArguments.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Confirmação");
        verifyNoInteractions(carga);
    }

    @Test
    void falhaOProcessoDepoisDePreservarRelatorioDaCargaRejeitada() throws Exception {
        var carga = mock(CargaInicialDatasetUseCase.class);
        when(carga.executar(any())).thenReturn(resultado("FAILED", "referência inválida"));
        var relatorio = diretorio.resolve("falha.json");
        var runner = new CargaInicialDatasetRunner(carga, JsonMapper.builder().build(), diretorio.toString(),
                relatorio.toString(), "C01", "admin", "CARREGAR_DADOS_SINTETICOS_C01");

        assertThatThrownBy(() -> runner.run(mock(ApplicationArguments.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("relatório sanitizado");
        assertThat(Files.readString(relatorio)).contains("FAILED", "referência inválida");
    }

    private static CargaInicialDatasetUseCase.Resultado resultado(String status, String erro) {
        var agora = Instant.parse("2026-10-23T12:00:00Z");
        return new CargaInicialDatasetUseCase.Resultado(UUID.randomUUID(), "C01", "admin", "a".repeat(64),
                status, agora, agora, List.of(), erro);
    }
}
