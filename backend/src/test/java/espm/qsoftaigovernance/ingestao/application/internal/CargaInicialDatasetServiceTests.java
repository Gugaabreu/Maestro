package espm.qsoftaigovernance.ingestao.application.internal;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Arquivo;
import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Comando;
import espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CargaInicialDatasetServiceTests {

    private static final Instant AGORA = Instant.parse("2026-10-23T12:00:00Z");
    private static final String ATOR = "platform-admin";
    private CargaInicialDatasetPort port;
    private CargaInicialDatasetService service;

    @TempDir
    Path diretorio;

    @BeforeEach
    void preparar() throws IOException {
        port = mock(CargaInicialDatasetPort.class);
        service = new CargaInicialDatasetService(port, Clock.fixed(AGORA, ZoneOffset.UTC));
        for (var nome : nomes()) Files.writeString(diretorio.resolve(nome), "cabecalho\n");
        when(port.prepararEscopo(any(), eq("C01"))).thenReturn(new CargaInicialDatasetPort.CargaInicialEscopo(
                Map.of(), Map.of(), Set.of(), Set.of()));
        when(port.carregar(any(), any(), anyString(), anyString(), eq("C01"), any()))
                .thenAnswer(invocacao -> arquivo(invocacao.getArgument(1), invocacao.getArgument(2),
                        invocacao.getArgument(3), "SUCCESS"));
    }

    @Test
    void executaOsDezesseteArquivosNaOrdemReferencialEConcluiAuditoria() {
        var resultado = service.executar(new Comando(diretorio, "C01", ATOR));

        assertThat(resultado.status()).isEqualTo("SUCCESS");
        assertThat(resultado.arquivos()).extracting(Arquivo::nome).containsExactlyElementsOf(nomes());
        assertThat(resultado.manifestoSha256()).hasSize(64);
        verify(port).validarAtorGlobal(ATOR);
        verify(port, times(17)).carregar(any(), any(), anyString(), anyString(), eq("C01"), any());
        verify(port).provisionarPessoasSinteticas("C01");
        verify(port).concluir(resultado.execucaoId(), AGORA);
        verify(port, never()).falhar(any(), any(), any(), any());
    }

    @Test
    void checksumJaCarregadoRegistraDuplicidadeSemPersistirNovamente() {
        when(port.arquivoJaCarregado(eq("C01"), eq("COMPANIES"), anyString())).thenReturn(true);
        when(port.registrarDuplicado(any(), any(), eq("COMPANIES"), anyString()))
                .thenAnswer(invocacao -> arquivo(invocacao.getArgument(1), "COMPANIES",
                        invocacao.getArgument(3), "DUPLICATE"));

        var resultado = service.executar(new Comando(diretorio, "C01", ATOR));

        assertThat(resultado.arquivos().getFirst().status()).isEqualTo("DUPLICATE");
        verify(port, times(16)).carregar(any(), any(), anyString(), anyString(), eq("C01"), any());
    }

    @Test
    void resolveAtorGlobalPorEmailAntesDeIniciarAuditoria() {
        var email = "admin@empresa.test";
        var atorResolvido = "platform-admin-01";
        when(port.localizarAtorGlobalPorEmail(email)).thenReturn(atorResolvido);

        var resultado = service.executar(new Comando(diretorio, "C01", email));

        assertThat(resultado.status()).isEqualTo("SUCCESS");
        assertThat(resultado.atorId()).isEqualTo(atorResolvido);
        verify(port).localizarAtorGlobalPorEmail(email);
        verify(port, never()).validarAtorGlobal(email);
        verify(port).iniciar(resultado.execucaoId(), "C01", atorResolvido,
                diretorio, resultado.manifestoSha256(), AGORA);
    }

    @Test
    void falhaInterrompeDependentesERegistraArquivoSemApagarArquivosAnteriores() {
        doThrow(new IllegalStateException("referência inválida")).when(port)
                .carregar(any(), any(), eq("DEPARTMENTS"), anyString(), eq("C01"), any());

        var resultado = service.executar(new Comando(diretorio, "C01", ATOR));

        assertThat(resultado.status()).isEqualTo("FAILED");
        assertThat(resultado.arquivos()).hasSize(1);
        assertThat(resultado.erro()).contains("referência inválida");
        verify(port, times(2)).carregar(any(), any(), anyString(), anyString(), eq("C01"), any());
        verify(port).registrarFalha(any(), argThat(arquivo -> "DEPARTMENTS".equals(arquivo.tipo())
                && "FAILED".equals(arquivo.status())));
        verify(port).falhar(any(), eq("departments.csv"), anyString(), eq(AGORA));
        verify(port, never()).concluir(any(UUID.class), any());
    }

    @Test
    void falhaAuditavelPreservaContagensDaTransacaoRevertida() {
        var detalhe = new Arquivo("departments.csv", "DEPARTMENTS", "checksum", "FAILED",
                12, 10, 2, 1, 0, 0, 0, "referência inválida");
        doThrow(new FalhaAuditavel(detalhe)).when(port)
                .carregar(any(), any(), eq("DEPARTMENTS"), anyString(), eq("C01"), any());

        var resultado = service.executar(new Comando(diretorio, "C01", ATOR));

        assertThat(resultado.status()).isEqualTo("FAILED");
        assertThat(resultado.arquivos()).hasSize(1);
        verify(port).registrarFalha(resultado.execucaoId(), detalhe);
        verify(port).falhar(resultado.execucaoId(), "departments.csv", "referência inválida", AGORA);
        verify(port, never()).provisionarPessoasSinteticas(anyString());
        verify(port, never()).concluir(any(UUID.class), any());
    }

    @Test
    void rejeitaTenantDiferenteArquivoAusenteEAtorInvalidoAntesDaAuditoria() throws IOException {
        assertThatThrownBy(() -> service.executar(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.executar(new Comando(diretorio.resolve("ausente"), "C01", ATOR)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.executar(new Comando(diretorio, " ", ATOR)))
                .isInstanceOf(IllegalArgumentException.class);
        Files.delete(diretorio.resolve("issues.csv"));
        assertThatThrownBy(() -> service.executar(new Comando(diretorio, "C01", ATOR)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("issues.csv");
        assertThatThrownBy(() -> service.executar(new Comando(diretorio, "C01", " ")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(port, never()).iniciar(any(), any(), any(), any(), any(), any());
    }

    @Test
    void falhaAoPrepararEscopoRegistraExecucaoSemInventarArquivoOuMensagem() {
        when(port.prepararEscopo(any(), eq("C01"))).thenThrow(new RuntimeException());

        var resultado = service.executar(new Comando(diretorio, "C01", ATOR));

        assertThat(resultado.status()).isEqualTo("FAILED");
        assertThat(resultado.erro()).isEqualTo("Falha não detalhada na carga inicial.");
        verify(port, never()).registrarFalha(any(), any());
        verify(port).falhar(any(), eq(null), eq("Falha não detalhada na carga inicial."), eq(AGORA));
    }

    @Test
    void manifestoMudaQuandoUmArquivoMuda() throws IOException {
        var manifestos = ArgumentCaptor.forClass(String.class);
        service.executar(new Comando(diretorio, "C01", ATOR));
        Files.writeString(diretorio.resolve("issues.csv"), "cabecalho\nlinha\n");
        service.executar(new Comando(diretorio, "C01", ATOR));

        verify(port, times(2)).iniciar(any(), eq("C01"), eq(ATOR), any(), manifestos.capture(), eq(AGORA));
        assertThat(manifestos.getAllValues()).doesNotHaveDuplicates();
    }

    private static Arquivo arquivo(Path caminho, String tipo, String hash, String status) {
        return new Arquivo(caminho.getFileName().toString(), tipo, hash, status,
                0, 0, 0, 0, 0, 0, 0, null);
    }

    private static final class FalhaAuditavel extends RuntimeException
            implements CargaInicialDatasetPort.FalhaArquivoAuditavel {
        private final Arquivo detalhe;

        private FalhaAuditavel(Arquivo detalhe) {
            super(detalhe.erro());
            this.detalhe = detalhe;
        }

        @Override
        public Arquivo resultado() {
            return detalhe;
        }
    }

    private static List<String> nomes() {
        return List.of("companies.csv", "departments.csv", "employees.csv", "projects.csv", "ai_tools.csv",
                "ai_models.csv", "approved_ai_tools.csv", "ai_licenses.csv", "ai_budgets.csv", "ai_billing.csv",
                "training_records.csv", "ai_usage_logs.csv", "security_events.csv", "issues.csv",
                "pull_requests.csv", "builds.csv", "deployments.csv");
    }
}
