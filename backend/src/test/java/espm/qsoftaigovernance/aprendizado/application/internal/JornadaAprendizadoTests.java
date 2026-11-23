package espm.qsoftaigovernance.aprendizado.application.internal;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;
import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.SUBMISSAO_NAO_PERMITIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.ContextoOferta;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Pessoa;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Publicacao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Tentativa;
import espm.qsoftaigovernance.aprendizado.domain.Oferta;
import espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class JornadaAprendizadoTests {
    private static final String EMPRESA = "C01";
    private static final String USUARIO = "usuario-sintetico";
    private static final String PERFIL = "COLLABORATOR";
    private static final ContextoOferta CONTEXTO_COLABORADOR =
            new ContextoOferta(Tela.PAINEL_COLABORADOR, null, null);
    private static final Pessoa PESSOA = new Pessoa(EMPRESA, "E01");
    private static final Instant AGORA = Instant.parse("2026-10-21T13:00:00Z");
    private static final Instant INICIO_MES = Instant.parse("2026-10-01T00:00:00Z");

    private final AprendizadoRepository repositorio = mock(AprendizadoRepository.class);
    private final AlertasFinOpsUseCase alertas = mock(AlertasFinOpsUseCase.class);
    private final ConsultarMetricasMvpUseCase metricas = mock(ConsultarMetricasMvpUseCase.class);
    private final ConsultarAlertasFinOpsUseCase alertasOrcamento = mock(ConsultarAlertasFinOpsUseCase.class);
    private PapelAcesso perfil = PapelAcesso.COLLABORATOR;
    private final EscopoEmpresaUseCase escopo = new EscopoEmpresaUseCase() {
        @Override
        public void exigirAcesso(String empresaId) {
            assertThat(empresaId).isEqualTo(EMPRESA);
        }

        @Override
        public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
            exigirAcesso(empresaId);
            return new ContextoUsoPessoal(PESSOA.funcionarioId(), "D01");
        }

        @Override
        public ContextoAprendizado exigirAprendizado(String empresaId) {
            exigirAcesso(empresaId);
            return new ContextoAprendizado(PESSOA.funcionarioId(), perfil);
        }
    };

    @BeforeEach
    void preservaInstanteDaOfertaQuandoAindaNaoHouveProgresso() {
        when(repositorio.ultimaInteracao(any(Oferta.class)))
                .thenAnswer(invocacao -> invocacao.<Oferta>getArgument(0).oferecidaEm());
    }

    @Test
    void dispensaRepetidaMantemEstadoEBloqueiaNovoPedidoNoMesmoMes() {
        var licao = licao("ML-P01");
        var original = publicacao(licao, Estado.INICIADA, AGORA.minus(1, ChronoUnit.DAYS), null);
        var oferta = original.oferta();
        var dispensada = new Publicacao(new Oferta(oferta.id(), oferta.licaoId(), oferta.regraId(), Estado.DISPENSADA,
                oferta.oferecidaEm(), oferta.periodo()), licao);
        when(repositorio.bloquearOferta(PESSOA, oferta.id())).thenReturn(true);
        when(repositorio.buscar(PESSOA, oferta.id())).thenReturn(Optional.of(original)).thenReturn(Optional.of(dispensada));
        when(repositorio.ultimaInteracao(oferta)).thenReturn(oferta.oferecidaEm());
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(dispensada));
        var servico = servico(AGORA);

        servico.dispensar(EMPRESA, oferta.id());
        servico.dispensar(EMPRESA, oferta.id());

        verify(repositorio, times(1)).atualizarEstado(PESSOA, oferta.id(), Estado.DISPENSADA);
        rejeita(() -> servico.pedir(EMPRESA, licao.codigo()), SUBMISSAO_NAO_PERMITIDA);
        verify(repositorio, never()).inserir(any(), any());

        var posterior = servico(Instant.parse("2026-11-01T00:00:00Z")).pedir(EMPRESA, licao.codigo());
        assertThat(posterior.ofertaId()).isNotEqualTo(oferta.id());
        var novaOferta = ArgumentCaptor.forClass(Oferta.class);
        verify(repositorio).inserir(eq(PESSOA), novaOferta.capture());
        assertThat(novaOferta.getValue().periodo()).isEqualTo("2026-11");
    }

    @Test
    void ofertaExpiradaBloqueiaSubmissaoEDeixaPedirNovoCiclo() {
        var licao = licao("ML-P01");
        var item = publicacao(licao, Estado.INICIADA, AGORA.minus(32, ChronoUnit.DAYS), null);
        var oferta = item.oferta();
        when(repositorio.bloquearOferta(PESSOA, oferta.id())).thenReturn(true);
        when(repositorio.buscar(PESSOA, oferta.id())).thenReturn(Optional.of(item));
        when(repositorio.ultimaInteracao(oferta)).thenReturn(oferta.oferecidaEm().plus(2, ChronoUnit.DAYS));
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(item));
        var servico = servico(AGORA);

        assertThat(servico.consultar(EMPRESA, null).ofertas()).isEmpty();
        rejeita(() -> servico.avaliar(EMPRESA, oferta.id(), "tentativa", "Texto sintético."),
                SUBMISSAO_NAO_PERMITIDA);
        verify(repositorio, never()).registrarTentativa(any(), any());

        var nova = servico.pedir(EMPRESA, licao.codigo());

        assertThat(nova.ofertaId()).isNotEqualTo(oferta.id());
        assertThat(nova.estado()).isEqualTo("OFERECIDA");
        verify(repositorio).atualizarEstado(PESSOA, oferta.id(), Estado.EXPIRADA);
    }

    @Test
    void pedidoRetornaOfertaConcluidaEnquantoAguardavaTravaDeExpiracao() {
        var licao = licao("ML-P01");
        var original = publicacao(licao, Estado.INICIADA, AGORA.minus(30, ChronoUnit.DAYS), null);
        var oferta = original.oferta();
        var concluida = comEstado(original, Estado.CONCLUIDA);
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(original));
        when(repositorio.bloquearOferta(PESSOA, oferta.id())).thenReturn(true);
        when(repositorio.buscar(PESSOA, oferta.id())).thenReturn(Optional.of(concluida));
        when(repositorio.ultimaInteracao(concluida.oferta())).thenReturn(AGORA.minusSeconds(1));

        var existente = servico(AGORA).pedir(EMPRESA, licao.codigo());

        assertThat(existente.ofertaId()).isEqualTo(oferta.id());
        assertThat(existente.estado()).isEqualTo("CONCLUIDA");
        verify(repositorio, never()).atualizarEstado(any(), any(), any());
        verify(repositorio, never()).inserir(any(), any());
    }

    @Test
    void pedidoEmNovoMesPreservaDispensaDaOfertaAnteriorEnquantoAguardavaTrava() {
        var licao = licao("ML-P01");
        var original = publicacao(licao, Estado.INICIADA, AGORA.minus(30, ChronoUnit.DAYS), null);
        var oferta = original.oferta();
        var dispensada = comEstado(original, Estado.DISPENSADA);
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(original));
        when(repositorio.bloquearOferta(PESSOA, oferta.id())).thenReturn(true);
        when(repositorio.buscar(PESSOA, oferta.id())).thenReturn(Optional.of(dispensada));

        var nova = servico(AGORA).pedir(EMPRESA, licao.codigo());

        assertThat(nova.ofertaId()).isNotEqualTo(oferta.id());
        assertThat(nova.estado()).isEqualTo("OFERECIDA");
        verify(repositorio, never()).atualizarEstado(any(), any(), any());
        verify(repositorio).inserir(eq(PESSOA), any(Oferta.class));
    }

    @Test
    void novoCicloAposAprovacaoRespeitaTrintaDias() {
        var licao = licao("ML-P01");
        var anterior = publicacao(licao, Estado.CONCLUIDA, AGORA.minus(30, ChronoUnit.DAYS), null);
        var idAnterior = anterior.oferta().id();
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(anterior));
        when(repositorio.tentativas(idAnterior)).thenReturn(List.of(
                new Tentativa(1, "aprovada", true, List.of("MARCADOR"), List.of(), anterior.oferta().oferecidaEm())
        ));

        var mantida = servico(AGORA.minusSeconds(1)).pedir(EMPRESA, licao.codigo());
        assertThat(mantida.ofertaId()).isEqualTo(idAnterior);
        verify(repositorio, never()).inserir(any(), any());

        var nova = servico(AGORA).pedir(EMPRESA, licao.codigo());
        assertThat(nova.ofertaId()).isNotEqualTo(idAnterior);
        assertThat(nova.tentativasRestantes()).isEqualTo(3);
        verify(repositorio).inserir(eq(PESSOA), any(Oferta.class));
    }

    @Test
    void ocorrenciaTemPrecedenciaEAOfertaManualNaoConsomeACotaContextual() {
        var ocorrencia = licao("ML-P01");
        var indicadorPrioritario = licao("ML-P03");
        var indicador = licao("ML-P02");
        var manual = licao("ML-P04");
        var regraOcorrencia = new Regra(UUID.randomUUID(), ocorrencia.tecnicaId(), "OCORRENCIA", true, 1, null, List.of());
        var regraIndicador = new Regra(UUID.randomUUID(), indicador.tecnicaId(), "INDICADOR", true, 20, null,
                List.of(new Condicao("MET-04", "ABAIXO", new BigDecimal("70"))));
        var regraPrioritaria = new Regra(UUID.randomUUID(), indicadorPrioritario.tecnicaId(), "INDICADOR", true, 30, null,
                List.of(new Condicao("MET-03", "ACIMA", new BigDecimal("200"))));
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(indicador, indicadorPrioritario, ocorrencia, manual));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(publicacao(manual, Estado.OFERECIDA, AGORA, null)));
        when(repositorio.regras(EMPRESA)).thenReturn(List.of(regraIndicador, regraPrioritaria, regraOcorrencia));
        when(alertas.existeBloqueioDeRiscoProprio(EMPRESA, USUARIO, INICIO_MES, AGORA)).thenReturn(true);
        when(metricas.consultarMeuUso(eq(EMPRESA), any())).thenAnswer(invocacao -> {
            ConsultaMetricasSeguranca consulta = invocacao.getArgument(1);
            return new ResultadoMetricasMvp("teste", consulta.inicioInclusivo(), consulta.fimExclusivo(), List.of(
                    metrica("MET-03", "450"), metrica("MET-04", "50")
            ));
        });

        servico(AGORA).efetivarContexto(EMPRESA, USUARIO, CONTEXTO_COLABORADOR);

        var ofertas = ArgumentCaptor.forClass(Oferta.class);
        verify(repositorio, times(2)).inserir(eq(PESSOA), ofertas.capture());
        assertThat(ofertas.getAllValues()).extracting(Oferta::regraId)
                .containsExactly(regraOcorrencia.id(), regraPrioritaria.id());
    }

    @Test
    void duasOfertasContextuaisRecentesPreenchemACotaMesmoAposDispensaOuConclusao() {
        var licao = licao("ML-P01");
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.ofertas(PESSOA)).thenReturn(List.of(
                publicacao(licao, Estado.DISPENSADA, AGORA.minus(1, ChronoUnit.DAYS), UUID.randomUUID()),
                publicacao(licao, Estado.CONCLUIDA, AGORA.minus(2, ChronoUnit.DAYS), UUID.randomUUID())
        ));

        servico(AGORA).efetivarContexto(EMPRESA, USUARIO, CONTEXTO_COLABORADOR);

        verify(repositorio, never()).inserir(any(), any());
        verify(repositorio, never()).regras(EMPRESA);
        verifyNoInteractions(alertas, metricas);
    }

    @Test
    void regraCombinadaNaoOfertaQuandoUmaMetricaEstaInconclusiva() {
        var licao = licao("ML-P03");
        var regra = new Regra(UUID.randomUUID(), licao.tecnicaId(), "INDICADOR", true, 1, null, List.of(
                new Condicao("MET-03", "ACIMA", new BigDecimal("200")),
                new Condicao("MET-04", "ABAIXO", new BigDecimal("70"))
        ));
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of(licao));
        when(repositorio.regras(EMPRESA)).thenReturn(List.of(regra));
        when(metricas.consultarMeuUso(eq(EMPRESA), any())).thenAnswer(invocacao -> {
            ConsultaMetricasSeguranca consulta = invocacao.getArgument(1);
            return new ResultadoMetricasMvp("teste", consulta.inicioInclusivo(), consulta.fimExclusivo(), List.of(
                    metrica("MET-03", "450"),
                    new ResultadoMetricasMvp.Metrica("MET-04", null, "PERCENTUAL",
                            ResultadoMetricasMvp.Estado.INCONCLUSIVO, null)
            ));
        });

        servico(AGORA).efetivarContexto(EMPRESA, USUARIO, CONTEXTO_COLABORADOR);

        verify(repositorio, never()).inserir(any(), any());
    }

    @Test
    void rejeitaChaveTextoOuNotaInvalidosAntesDeAlterarOferta() {
        var servico = servico(AGORA);
        var id = UUID.randomUUID();

        rejeita(() -> servico.avaliar(EMPRESA, id, null, "Exercício"), INVALIDO);
        rejeita(() -> servico.avaliar(EMPRESA, id, " ", "Exercício"), INVALIDO);
        rejeita(() -> servico.avaliar(EMPRESA, id, "x".repeat(129), "Exercício"), INVALIDO);
        rejeita(() -> servico.avaliar(EMPRESA, id, "tentativa", " "), INVALIDO);
        rejeita(() -> servico.avaliar(EMPRESA, id, "tentativa", "x".repeat(50_001)), INVALIDO);
        rejeita(() -> servico.registrarUtilidade(EMPRESA, id, 0), INVALIDO);
        rejeita(() -> servico.registrarUtilidade(EMPRESA, id, 6), INVALIDO);

        verifyNoInteractions(repositorio);
    }

    @Test
    void rejeitaPassoDesconhecidoOuSaltoDeEtapaENotaAntesDaConclusao() {
        var item = publicacao(licao("ML-P01"), Estado.INICIADA, AGORA, null);
        var oferta = item.oferta();
        when(repositorio.bloquearOferta(PESSOA, oferta.id())).thenReturn(true);
        when(repositorio.buscar(PESSOA, oferta.id())).thenReturn(Optional.of(item));
        when(repositorio.ultimaInteracao(oferta)).thenReturn(AGORA);
        when(repositorio.passos(oferta.id())).thenReturn(List.of(Oferta.Passo.TEORIA));
        var servico = servico(AGORA);

        rejeita(() -> servico.registrarPasso(EMPRESA, oferta.id(), "OUTRO"), INVALIDO);
        rejeita(() -> servico.registrarPasso(EMPRESA, oferta.id(), "DESAFIO"), SUBMISSAO_NAO_PERMITIDA);
        rejeita(() -> servico.registrarUtilidade(EMPRESA, oferta.id(), 4), SUBMISSAO_NAO_PERMITIDA);

        verify(repositorio, never()).registrarPasso(any(), any(), any());
        verify(repositorio, never()).registrarUtilidade(any(), eq(4), any());
    }

    @Test
    void telaPrecisaCorresponderAoPerfilDoTitular() {
        when(repositorio.catalogo(PERFIL)).thenReturn(List.of());
        var servico = servico(AGORA);

        assertThat(servico.consultar(EMPRESA, Tela.PAINEL_COLABORADOR).ofertas()).isEmpty();
        assertThatThrownBy(() -> servico.consultar(EMPRESA, Tela.PAINEL_GESTOR))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        assertThatThrownBy(() -> servico.consultar(EMPRESA, Tela.PAINEL_ADMIN))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        assertThatThrownBy(() -> servico.efetivarContexto(EMPRESA, USUARIO, contextoGestor(
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 1))))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        verifyNoInteractions(alertas, metricas, alertasOrcamento);
    }

    @Test
    void gestorAceitaJanelaDoPainelEPosteriorAoPeriodoAtualERejeitada() {
        perfil = PapelAcesso.MANAGER;
        when(repositorio.catalogo("MANAGER")).thenReturn(List.of());
        var servico = servico(AGORA);

        var painel = servico.efetivarContexto(EMPRESA, USUARIO, contextoGestor(
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 1)));
        assertThat(painel.ofertas()).isEmpty();

        rejeita(() -> servico.efetivarContexto(EMPRESA, USUARIO, contextoGestor(
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 1))), INVALIDO);
        verifyNoInteractions(alertas, metricas, alertasOrcamento);
    }

    private static ContextoOferta contextoGestor(LocalDate from, LocalDate to) {
        return new ContextoOferta(Tela.PAINEL_GESTOR, from, to);
    }

    private JornadaAprendizadoService servico(Instant agora) {
        var sinais = new SinaisAprendizado(alertas, metricas, alertasOrcamento, mock(RankingMetricasUseCase.class));
        return new JornadaAprendizadoService(repositorio, escopo, sinais, Clock.fixed(agora, ZoneOffset.UTC));
    }

    private static Licao licao(String codigo) {
        return new Licao(UUID.randomUUID(), UUID.randomUUID(), codigo, "Lição de teste", 120,
                "Teoria", "Conceito", "Prática", "Desafio", "CURADA", null);
    }

    private static Publicacao publicacao(Licao licao, Estado estado, Instant instante, UUID regraId) {
        var periodo = YearMonth.from(instante.atOffset(ZoneOffset.UTC)).toString();
        var oferta = new Oferta(UUID.randomUUID(), licao.id(), regraId, estado, instante, periodo);
        return new Publicacao(oferta, licao);
    }

    private static Publicacao comEstado(Publicacao anterior, Estado estado) {
        var oferta = anterior.oferta();
        return new Publicacao(new Oferta(oferta.id(), oferta.licaoId(), oferta.regraId(), estado,
                oferta.oferecidaEm(), oferta.periodo()), anterior.licao());
    }

    private static ResultadoMetricasMvp.Metrica metrica(String codigo, String valor) {
        return new ResultadoMetricasMvp.Metrica(codigo, new BigDecimal(valor), "TESTE",
                ResultadoMetricasMvp.Estado.CONCLUSIVO, null);
    }

    private static void rejeita(Runnable operacao, AprendizadoException.Tipo tipo) {
        assertThatThrownBy(operacao::run).isInstanceOfSatisfying(AprendizadoException.class,
                erro -> assertThat(erro.tipo()).isEqualTo(tipo));
    }
}
