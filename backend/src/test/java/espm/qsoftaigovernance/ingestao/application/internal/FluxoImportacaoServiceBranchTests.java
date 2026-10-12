package espm.qsoftaigovernance.ingestao.application.internal;

import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.AnalisarArquivoCommand;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Lote;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.application.spi.ArquivoCsvParser;
import espm.qsoftaigovernance.ingestao.application.spi.LoteImportacaoRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FluxoImportacaoServiceBranchTests {

    private static final Instant AGORA = Instant.parse("2026-10-12T12:00:00Z");
    private ArquivoCsvParser parser;
    private LoteImportacaoRepository repository;
    private HistoricoImportacaoUseCase historico;
    private FluxoImportacaoService service;

    @BeforeEach
    void preparar() {
        parser = mock(ArquivoCsvParser.class);
        repository = mock(LoteImportacaoRepository.class);
        historico = mock(HistoricoImportacaoUseCase.class);
        service = new FluxoImportacaoService(
                parser, repository, mock(RegistrarConsumoIaUseCase.class), historico,
                Clock.fixed(AGORA, ZoneOffset.UTC)
        );
    }

    @Test
    void uploadRejeitaComandoIdentificadoresConteudoAusenteEArquivoGrande() {
        assertThatThrownBy(() -> service.analisar(null)).isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.analisar(comando(null, "usuario", "companies.csv", bytes(), null)))
                .isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.analisar(comando("empresa", " ", "companies.csv", bytes(), null)))
                .isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "companies.csv", null, null)))
                .isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "companies.csv", new byte[0], null)))
                .isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.analisar(comando(
                "empresa", "usuario", "companies.csv", new byte[5 * 1024 * 1024 + 1], null
        ))).isInstanceOf(ImportacaoException.class)
                .satisfies(exception -> assertThat(((ImportacaoException) exception).tipo())
                        .isEqualTo(ImportacaoException.Tipo.ARQUIVO_MUITO_GRANDE));
        verifyNoInteractions(parser, repository);
    }

    @Test
    void nomeDoArquivoRejeitaCadaFormatoInvalido() {
        for (String nome : new String[]{null, " ", "/", "x".repeat(252) + ".csv", "arquivo\n.csv", "arquivo.txt"}) {
            assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", nome, bytes(), null)))
                    .isInstanceOf(ImportacaoException.class);
        }
        verifyNoInteractions(parser, repository);
    }

    @Test
    void nomeDoArquivoRemoveCaminhoEAceitaExtensaoSemDiferenciarMaiusculas() {
        prepararAnalise(TipoArquivoCsv.COMPANIES, "v1");

        var lote = service.analisar(comando("empresa", "usuario", "C:\\temporario\\companies.CSV", bytes(), null));

        assertThat(lote.nomeArquivo()).isEqualTo("companies.CSV");
        assertThat(lote.status()).isEqualTo(StatusLote.PRONTO);
        verify(parser).analisar("companies.CSV", bytes(), "empresa");
    }

    @Test
    void paginacaoRejeitaCadaLimiteEConsultaFaixaValida() {
        assertThatThrownBy(() -> service.consultarHistorico("empresa", -1, 20)).isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.consultarHistorico("empresa", 1_000_001, 20)).isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.consultarHistorico("empresa", 0, 0)).isInstanceOf(ImportacaoException.class);
        assertThatThrownBy(() -> service.consultarHistorico("empresa", 0, 101)).isInstanceOf(ImportacaoException.class);

        service.consultarHistorico("empresa", 1_000_000, 100);
        verify(repository).buscarHistorico("empresa", 1_000_000, 100);
    }

    @Test
    void cancelamentoRejeitaEstadosFinaisEConcorrencia() {
        for (var status : List.of(StatusLote.CONFIRMADO, StatusLote.CANCELADO, StatusLote.DUPLICADO)) {
            when(repository.buscar("empresa", "lote")).thenReturn(Optional.of(lote(status)));
            assertThatThrownBy(() -> service.cancelar("empresa", "lote"))
                    .isInstanceOf(ImportacaoException.class)
                    .satisfies(exception -> assertThat(((ImportacaoException) exception).tipo())
                            .isEqualTo(ImportacaoException.Tipo.LOTE_NAO_CANCELAVEL));
        }

        when(repository.buscar("empresa", "lote")).thenReturn(Optional.of(lote(StatusLote.PRONTO)));
        when(repository.transicionar("empresa", "lote", StatusLote.PRONTO, StatusLote.CANCELADO, AGORA))
                .thenReturn(false);
        assertThatThrownBy(() -> service.cancelar("empresa", "lote"))
                .isInstanceOf(ImportacaoException.class);
    }

    @Test
    void cancelamentoValidoAtualizaHistorico() {
        when(repository.buscar("empresa", "lote")).thenReturn(Optional.of(lote(StatusLote.COM_ERROS)));
        when(repository.transicionar("empresa", "lote", StatusLote.COM_ERROS, StatusLote.CANCELADO, AGORA))
                .thenReturn(true);

        var cancelado = service.cancelar("empresa", "lote");

        assertThat(cancelado.status()).isEqualTo(StatusLote.CANCELADO);
        assertThat(cancelado.canceladoEm()).isEqualTo(AGORA);
        verify(historico).atualizarLote("empresa", cancelado);
    }

    @Test
    void reprocessamentoRejeitaLoteAusenteDuplicadoIncompativelEComVersaoPosterior() {
        prepararAnalise(TipoArquivoCsv.COMPANIES, "v1");
        when(repository.buscarParaAtualizacao("empresa", "anterior")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "companies.csv", bytes(), "anterior")))
                .isInstanceOf(ImportacaoException.class);

        when(repository.buscarParaAtualizacao("empresa", "anterior"))
                .thenReturn(Optional.of(lote(StatusLote.DUPLICADO)));
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "companies.csv", bytes(), "anterior")))
                .isInstanceOf(ImportacaoException.class);

        when(repository.buscarParaAtualizacao("empresa", "anterior"))
                .thenReturn(Optional.of(lote(StatusLote.PRONTO)));
        prepararAnalise(TipoArquivoCsv.DEPARTMENTS, "v1");
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "departments.csv", bytes(), "anterior")))
                .isInstanceOf(ImportacaoException.class);

        prepararAnalise(TipoArquivoCsv.COMPANIES, "v1");
        when(repository.existeVersaoPosterior("empresa", "lote")).thenReturn(true);
        assertThatThrownBy(() -> service.analisar(comando("empresa", "usuario", "companies.csv", bytes(), "anterior")))
                .isInstanceOf(ImportacaoException.class);
    }

    private void prepararAnalise(TipoArquivoCsv tipo, String versao) {
        when(parser.analisar(anyString(), any(byte[].class), anyString()))
                .thenReturn(new ArquivoCsvParser.Resultado(tipo, versao, List.of()));
        when(repository.buscarPorChaveIdempotencia(anyString(), any(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(repository.registrarChaveIdempotencia(any())).thenReturn(true);
    }

    private static AnalisarArquivoCommand comando(
            String empresa, String usuario, String nome, byte[] conteudo, String anterior
    ) {
        return new AnalisarArquivoCommand(empresa, usuario, nome, conteudo, anterior);
    }

    private static byte[] bytes() {
        return "conteudo".getBytes(StandardCharsets.UTF_8);
    }

    private static Lote lote(StatusLote status) {
        return new Lote(
                "lote", "empresa", "companies.csv", TipoArquivoCsv.COMPANIES, "v1", "hash",
                1, null, status == StatusLote.DUPLICADO ? "canonico" : null, status,
                1, 1, 0, AGORA.minusSeconds(60),
                status == StatusLote.CONFIRMADO ? AGORA : null,
                status == StatusLote.CANCELADO ? AGORA : null
        );
    }
}
