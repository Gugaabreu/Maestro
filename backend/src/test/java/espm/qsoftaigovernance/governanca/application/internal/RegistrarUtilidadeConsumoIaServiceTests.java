package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInelegivelException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInvalidaException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeNaoEncontradaException;
import espm.qsoftaigovernance.governanca.application.spi.AvaliacaoUtilidadeRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RegistrarUtilidadeConsumoIaServiceTests {
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void rejeitaIdentificadoresDeUsoInvalidosAntesDeConsultarEscopoOuRepositorio() {
        var repository = mock(AvaliacaoUtilidadeRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var service = new RegistrarUtilidadeConsumoIaService(repository, escopo, RELOGIO);

        assertThatThrownBy(() -> service.registrar(null, 3))
                .isInstanceOf(AvaliacaoUtilidadeInvalidaException.class);
        assertThatThrownBy(() -> service.registrar(" ", 3))
                .isInstanceOf(AvaliacaoUtilidadeInvalidaException.class);
        assertThatThrownBy(() -> service.registrar("U".repeat(65), 3))
                .isInstanceOf(AvaliacaoUtilidadeInvalidaException.class);

        verifyNoInteractions(repository, escopo);
    }

    @Test
    void rejeitaNotasForaDaEscalaAntesDeConsultarEscopoOuRepositorio() {
        var repository = mock(AvaliacaoUtilidadeRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var service = new RegistrarUtilidadeConsumoIaService(repository, escopo, RELOGIO);

        assertThatThrownBy(() -> service.registrar("U-1", 0))
                .isInstanceOf(AvaliacaoUtilidadeInvalidaException.class);
        assertThatThrownBy(() -> service.registrar("U-1", 6))
                .isInstanceOf(AvaliacaoUtilidadeInvalidaException.class);

        verifyNoInteractions(repository, escopo);
    }

    @Test
    void usaSomenteEmpresaEColaboradorDerivadosDoToken() {
        var repository = mock(AvaliacaoUtilidadeRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP-1", "USER-1"));
        when(repository.consultarSituacao("U-1", "EMP-1", "USER-1"))
                .thenReturn(AvaliacaoUtilidadeRepository.SituacaoRegistro.ELEGIVEL);

        new RegistrarUtilidadeConsumoIaService(repository, escopo, RELOGIO).registrar("U-1", 4);

        verify(repository).inserir("U-1", 4, java.time.LocalDateTime.of(2026, 11, 6, 12, 0));
    }

    @Test
    void naoDistingueRegistroInexistenteDeRegistroForaDoEscopo() {
        var repository = mock(AvaliacaoUtilidadeRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP-1", "USER-1"));
        when(repository.consultarSituacao("U-OUTRO", "EMP-1", "USER-1"))
                .thenReturn(AvaliacaoUtilidadeRepository.SituacaoRegistro.NAO_ENCONTRADO);

        assertThatThrownBy(() -> new RegistrarUtilidadeConsumoIaService(repository, escopo, RELOGIO)
                .registrar("U-OUTRO", 4)).isInstanceOf(AvaliacaoUtilidadeNaoEncontradaException.class);
    }

    @Test
    void rejeitaRegistroSemSucessoTecnico() {
        var repository = mock(AvaliacaoUtilidadeRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP-1", "USER-1"));
        when(repository.consultarSituacao("U-FAIL", "EMP-1", "USER-1"))
                .thenReturn(AvaliacaoUtilidadeRepository.SituacaoRegistro.INELEGIVEL);

        assertThatThrownBy(() -> new RegistrarUtilidadeConsumoIaService(repository, escopo, RELOGIO)
                .registrar("U-FAIL", 4)).isInstanceOf(AvaliacaoUtilidadeInelegivelException.class);
    }
}
