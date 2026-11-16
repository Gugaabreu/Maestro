package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Estado;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Fonte;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Caso;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Evento;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Pacote;
import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos.Processo;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AnalisarProcessoSinteticoTests {
    private static Pacote base;
    private static Fonte fonte;

    @BeforeAll
    static void carregarBase() throws IOException {
        var recurso = new ClassPathResource("processos/sui378-v1.1.0.json.gz");
        try (var entrada = new GZIPInputStream(recurso.getInputStream())) {
            base = JsonMapper.builder().build().readValue(entrada, Pacote.class);
        }
        fonte = new Fonte(base.fonte(), base.versao(), base.sha256Eventos(),
                AnalisarProcessoSintetico.VERSAO, base.minimoCasos());
    }

    @ParameterizedTest(name = "{0} {1} {2}")
    @CsvSource({
            "CALIBRATION,C01,REPETICAO_PREDOMINANTE",
            "CALIBRATION,C05,REPETICAO_PARCIAL_COM_EXCECOES",
            "CALIBRATION,C09,AMOSTRA_INSUFICIENTE",
            "CALIBRATION,C12,DUPLA_CONFERENCIA_OBSERVADA",
            "CALIBRATION,C15,DADOS_INCOMPLETOS",
            "EVALUATION,C02,REPETICAO_PREDOMINANTE",
            "EVALUATION,C06,REPETICAO_PARCIAL_COM_EXCECOES",
            "EVALUATION,C10,AMOSTRA_INSUFICIENTE",
            "EVALUATION,C13,DUPLA_CONFERENCIA_OBSERVADA"
    })
    void classificaEscopoDasReferenciasSemLerRotulos(String particao, String empresa, Estado esperado) {
        var processo = processo(empresa);
        var casos = processo.casos().stream().filter(caso -> caso.particao().equals(particao)).toList();
        var resultado = AnalisarProcessoSintetico.analisar(new Processo(empresa, processo.id(), processo.nome(), casos), fonte);
        assertThat(resultado.estado()).isEqualTo(esperado);
        assertThat(resultado.evidencias().casos()).isEqualTo(casos.size());
    }

    @Test
    void avaliacaoE05MantemSequenciaValidaMasAbstemDuracao() {
        var processo = processo("C16");
        var casos = processo.casos().stream().filter(caso -> caso.particao().equals("EVALUATION")).toList();
        var resultado = AnalisarProcessoSintetico.analisar(new Processo("C16", processo.id(), processo.nome(), casos), fonte);
        assertThat(resultado.estado()).isEqualTo(Estado.SEM_PADRAO_OBSERVADO);
        assertThat(resultado.evidencias().casosComSequenciaValida()).isEqualTo(10);
        assertThat(resultado.evidencias().casosComDuracaoValida()).isZero();
        assertThat(resultado.evidencias().eventosIncompletos()).isEqualTo(10);
        assertThat(resultado.proposta()).isNull();
    }

    @Test
    void evidenciaMantemRotasSeparadasERegistraAbstencao() {
        var resultado = AnalisarProcessoSintetico.analisar(processo("C05"), fonte);
        var evidencias = resultado.evidencias();
        assertThat(evidencias.casosComSequenciaValida()).isEqualTo(20);
        assertThat(evidencias.casosComRepeticao()).isEqualTo(8);
        assertThat(evidencias.casosComRotaExcepcional()).isEqualTo(4);
        assertThat(evidencias.variantes()).extracting(item -> item.casos()).containsExactly(8, 8, 4);
        assertThat(resultado.proposta().restricao()).contains("encaminhamento ao especialista", "decisão final com a equipe");
        var absteve = AnalisarProcessoSintetico.analisar(processo("C09"), fonte);
        assertThat(absteve.evidencias().casosComRepeticao()).isNull();
        assertThat(absteve.evidencias().variantes()).isEmpty();
        assertThat(absteve.proposta()).isNull();
    }

    @Test
    void separaZeroValidoDeDuracaoAusente() {
        var rota = List.of(new Evento(1, "Receber", "SISTEMA", null), new Evento(2, "Analisar", "ANALISTA", 10L));
        var casos = IntStream.range(0, 10).mapToObj(i -> new Caso("CASO-" + i, "CALIBRATION", rota)).toList();
        var resultado = AnalisarProcessoSintetico.analisar(new Processo("C01", "PROC-001", "Processo", casos), fonte);
        assertThat(resultado.estado()).isEqualTo(Estado.SEM_PADRAO_OBSERVADO);
        assertThat(resultado.evidencias().casosComSequenciaValida()).isEqualTo(10);
        assertThat(resultado.evidencias().casosComDuracaoValida()).isZero();
        assertThat(resultado.evidencias().eventosIncompletos()).isEqualTo(10);
        assertThat(resultado.evidencias().casosComRepeticao()).isZero();
        assertThat(resultado.proposta()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"5,false,REPETICAO_PARCIAL", "0,true,ROTA_EXCEPCIONAL_OBSERVADA"})
    void distingueMaioriaDeMetadeERotaExcepcionalSemRepeticao(int repetidos, boolean excecao, Estado esperado) {
        var casos = IntStream.range(0, 10).mapToObj(i -> new Caso("CASO-" + i, "CALIBRATION", List.of(
                new Evento(1, "Analisar", "ANALISTA", 1L),
                new Evento(2, i < repetidos ? "Analisar" : excecao ? "Encaminhar para análise especializada" : "Concluir",
                        "ANALISTA", 1L)))).toList();
        var resultado = AnalisarProcessoSintetico.analisar(new Processo("C01", "PROC-001", "Processo", casos), fonte);
        assertThat(resultado.estado()).isEqualTo(esperado);
        assertThat(resultado.evidencias().casosComRepeticao()).isEqualTo(repetidos);
        assertThat(resultado.proposta()).isNotNull();
    }

    @Test
    void escopoAdministrativoTambemEhExigidoNoCasoDeUso() {
        var escopo = mock(EscopoEmpresaUseCase.class);
        var repositorio = mock(BaseProcessosSinteticos.class);
        var servico = new ConsultarDiagnosticoProcessoService(escopo, repositorio);
        var perfisSemAcesso = List.of(new EscopoEmpresaUseCase.ContextoMetricas("COL", null),
                new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP"),
                new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, "ADMIN-GLOBAL"));
        for (var perfil : perfisSemAcesso) {
            when(escopo.exigirConsultaMetricas("C01")).thenReturn(perfil);
            assertThatThrownBy(() -> servico.consultar("C01", "PROC-001")).isInstanceOf(AcessoEmpresaNegadoException.class);
        }
        verifyNoInteractions(repositorio);
    }

    private static Processo processo(String empresa) {
        return base.processos().stream().filter(item -> item.empresa().equals(empresa)).findFirst().orElseThrow();
    }
}
