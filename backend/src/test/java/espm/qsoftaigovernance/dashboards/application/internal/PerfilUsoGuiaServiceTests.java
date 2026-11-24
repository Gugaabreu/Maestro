package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Avaliacao;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.ContextoOferta;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Detalhe;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Painel;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Resumo;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PerfilUsoGuiaServiceTests {
    private static final String EMPRESA = "C01";
    private static final String COLABORADOR = "E0205";
    private static final LocalDate PERIODO = LocalDate.of(2026, 7, 1);

    @Test
    void recomendaLicaoCuradaDoCatalogoEComparaComJanelaAnterior() {
        var perfis = new PerfisFake();
        perfis.inferencias.put(PERIODO, perfil("BR"));
        perfis.inferencias.put(PERIODO.minusMonths(1), perfil("BL"));
        var service = service(perfis);

        var guia = service.consultarPessoal(EMPRESA, PERIODO);

        assertThat(guia.statusPerfil()).isEqualTo("PUBLICADO");
        assertThat(guia.estadoComparacao()).isEqualTo("PERFIL_ALTERADO");
        assertThat(guia.previousProfileId()).isEqualTo("BL");
        assertThat(guia.sugestoes()).singleElement().satisfies(sugestao -> {
            assertThat(sugestao.codigoLicao()).isEqualTo("ML-P04");
            assertThat(sugestao.origem()).isEqualTo(PerfilUsoGuiaUseCase.Origem.REGRA_CATALOGO);
            assertThat(sugestao.base()).isEqualTo(PerfilUsoGuiaUseCase.Base.MODELO_ML);
            assertThat(sugestao.regra()).isEqualTo("SUI-402-PERFIL-1.0");
            assertThat(sugestao.justificativa()).contains("mais curtos", "não indica erro", "frequência");
        });
    }

    @Test
    void semPerfilOfereceSomenteOrientacaoGeralDoCatalogo() {
        var service = service(new PerfisFake());

        var guia = service.consultarPessoal(EMPRESA, PERIODO);

        assertThat(guia.statusPerfil()).isEqualTo("SEM_PUBLICACAO");
        assertThat(guia.profileId()).isNull();
        assertThat(guia.sugestoes()).singleElement().satisfies(sugestao -> {
            assertThat(sugestao.codigoLicao()).isEqualTo("ML-P04");
            assertThat(sugestao.origem()).isEqualTo(PerfilUsoGuiaUseCase.Origem.ORIENTACAO_GERAL);
            assertThat(sugestao.base()).isEqualTo(PerfilUsoGuiaUseCase.Base.SEM_PERFIL);
        });
    }

    private static PerfilUsoGuiaService service(PerfisFake perfis) {
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { assertThat(empresaId).isEqualTo(EMPRESA); }
            @Override public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
                exigirAcesso(empresaId);
                return new ContextoUsoPessoal(COLABORADOR, "D01");
            }
        };
        return new PerfilUsoGuiaService(perfis, escopo, new CatalogoFake());
    }

    private static Inferencia perfil(String id) {
        return new Inferencia("ELIGIBLE", "FIVE_OR_MORE_REQUESTS", id, new BigDecimal("500"), null,
                null, new BigDecimal("40"), null);
    }

    private static class PerfisFake implements PerfisIaRepository {
        private final Map<LocalDate, Inferencia> inferencias = new HashMap<>();
        @Override public Optional<Inferencia> consultar(String empresa, String colaborador, LocalDate periodo) {
            assertThat(empresa).isEqualTo(EMPRESA);
            assertThat(colaborador).isEqualTo(COLABORADOR);
            return Optional.ofNullable(inferencias.get(periodo));
        }
        @Override public List<Contagem> agrupar(String empresa, String departamento, LocalDate periodo) { return List.of(); }
    }

    private static class CatalogoFake implements AprendizadoUseCase {
        private final Painel painel = new Painel(List.of(), List.of(
                new Tecnica("ML-P01", "Dados fictícios e anonimização em prompts"),
                new Tecnica("ML-P04", "Dizer o objetivo e o contexto antes de pedir"),
                new Tecnica("ML-P05", "Pedir o formato de saída que você vai usar"),
                new Tecnica("ML-P07", "Revisar o resultado antes de usar"),
                new Tecnica("ML-G01", "Conclusivo, inconclusivo e por que ausência não é zero")));
        @Override public Painel consultar(String empresaId, Tela tela) { return painel; }
        @Override public Painel efetivarContexto(String empresaId, String usuarioAutenticado, ContextoOferta contexto) { throw new UnsupportedOperationException(); }
        @Override public Resumo pedir(String empresaId, String codigoTecnica) { throw new UnsupportedOperationException(); }
        @Override public Detalhe detalhar(String empresaId, UUID ofertaId) { throw new UnsupportedOperationException(); }
        @Override public void registrarPasso(String empresaId, UUID ofertaId, String nomePasso) { throw new UnsupportedOperationException(); }
        @Override public void dispensar(String empresaId, UUID ofertaId) { throw new UnsupportedOperationException(); }
        @Override public Avaliacao avaliar(String empresaId, UUID ofertaId, String chave, String texto) { throw new UnsupportedOperationException(); }
        @Override public void registrarUtilidade(String empresaId, UUID ofertaId, Integer nota) { throw new UnsupportedOperationException(); }
    }
}
