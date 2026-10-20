package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.spi.AutenticacaoRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AuditarAutorizacaoServiceBranchTests {

    @Test
    void normalizaOrigemAusenteEPreservaOrigemValida() {
        var repository = mock(AutenticacaoRepository.class);
        var service = new AuditarAutorizacaoService(
                repository, Clock.fixed(Instant.parse("2026-10-12T12:00:00Z"), ZoneOffset.UTC)
        );
        service.registrarNegado("usuario", "empresa", null);
        service.registrarNegado("usuario", "empresa", " ");
        service.registrarNegado("usuario", "empresa", "catalog-scope");

        var origem = ArgumentCaptor.forClass(String.class);
        verify(repository, times(3)).registrarEventoAutenticacao(
                any(), org.mockito.ArgumentMatchers.eq("usuario"),
                org.mockito.ArgumentMatchers.eq("empresa"), isNull(), isNull(), any(), any(),
                origem.capture(), any()
        );
        assertThat(origem.getAllValues()).containsExactly("authorization", "authorization", "catalog-scope");
    }

    @Test
    void limitaOrigemAoTamanhoPersistivel() {
        var repository = mock(AutenticacaoRepository.class);
        var service = new AuditarAutorizacaoService(repository, Clock.systemUTC());
        service.registrarNegado("usuario", "empresa", "x".repeat(129));

        var origem = ArgumentCaptor.forClass(String.class);
        verify(repository).registrarEventoAutenticacao(
                any(), any(), any(), isNull(), isNull(), any(), any(), origem.capture(), any()
        );
        assertThat(origem.getValue()).hasSize(128);
    }

    @Test
    void registraAutorizacaoPermitidaNaTrilhaExistente() {
        var repository = mock(AutenticacaoRepository.class);
        var service = new AuditarAutorizacaoService(repository, Clock.systemUTC());

        service.registrarPermitido("admin-global", "empresa", "metrics-platform-admin-scope");

        verify(repository).registrarEventoAutenticacao(
                any(), org.mockito.ArgumentMatchers.eq("admin-global"),
                org.mockito.ArgumentMatchers.eq("empresa"), org.mockito.ArgumentMatchers.eq("empresa"), isNull(),
                org.mockito.ArgumentMatchers.eq(
                        espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.AUTHORIZATION
                ),
                org.mockito.ArgumentMatchers.eq(
                        espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.SUCCESS
                ),
                org.mockito.ArgumentMatchers.eq("metrics-platform-admin-scope"), any()
        );
    }

    @Test
    void diferenciaEmpresaAutenticadaDaEmpresaAlvo() {
        var repository = mock(AutenticacaoRepository.class);
        var service = new AuditarAutorizacaoService(repository, Clock.systemUTC());

        service.registrarNegado("admin-global", null, "empresa-alvo", "metrics-platform-company-scope");

        verify(repository).registrarEventoAutenticacao(
                any(), org.mockito.ArgumentMatchers.eq("admin-global"), isNull(),
                org.mockito.ArgumentMatchers.eq("empresa-alvo"), isNull(),
                org.mockito.ArgumentMatchers.eq(
                        espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.AUTHORIZATION
                ),
                org.mockito.ArgumentMatchers.eq(
                        espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.DENIED
                ),
                org.mockito.ArgumentMatchers.eq("metrics-platform-company-scope"), any()
        );
    }
}
