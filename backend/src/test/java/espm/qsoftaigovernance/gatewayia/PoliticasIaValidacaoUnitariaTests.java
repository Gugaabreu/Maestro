package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.PoliticaInvalidaException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaNaoEncontradaException;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.CategoriaRiscoPolitica;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.Entrada;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.Status;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.TipoRegra;
import espm.qsoftaigovernance.gatewayia.infrastructure.persistence.AlertaGovernancaJdbcService;
import espm.qsoftaigovernance.gatewayia.infrastructure.persistence.PoliticasIaJdbcService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class PoliticasIaValidacaoUnitariaTests {

    private static final Instant AGORA = Instant.parse("2026-10-09T12:00:00Z");
    private PoliticasIaJdbcService service;

    @BeforeEach
    void preparar() {
        service = new PoliticasIaJdbcService(
                mock(JdbcTemplate.class), Clock.fixed(AGORA, ZoneOffset.UTC),
                mock(AlertaGovernancaJdbcService.class)
        );
    }

    @Test
    void aceitaAsTresCombinacoesValidasDeRegra() {
        assertValid(entrada(TipoRegra.LIMITE_TOKENS_SAIDA, 10, null, null));
        assertValid(entrada(TipoRegra.LIMITE_CUSTO_ESTIMADO_USD, null, BigDecimal.ZERO, null));
        assertValid(entrada(TipoRegra.CATEGORIA_RISCO_BLOQUEADA, null, null, CategoriaRiscoPolitica.ALTO));
    }

    @Test
    void rejeitaCamposBasicosAusentesEVigenciaInvalida() {
        assertInvalid(null);
        assertInvalid(new Entrada(null, TipoRegra.LIMITE_TOKENS_SAIDA, null, null, 10, null, null,
                AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada(" ", TipoRegra.LIMITE_TOKENS_SAIDA, null, null, 10, null, null,
                AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada("x".repeat(151), TipoRegra.LIMITE_TOKENS_SAIDA, null, null, 10, null,
                null, AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada("Política", null, null, null, 10, null, null,
                AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada("Política", TipoRegra.LIMITE_TOKENS_SAIDA, null, null, 10, null, null,
                null, null, Status.ATIVA));
        assertInvalid(new Entrada("Política", TipoRegra.LIMITE_TOKENS_SAIDA, null, null, 10, null, null,
                AGORA, AGORA, Status.ATIVA));
    }

    @Test
    void rejeitaEscopoParcialOuIdentificadorMalformado() {
        assertInvalid(new Entrada("Política", TipoRegra.LIMITE_TOKENS_SAIDA, "tool", null, 10, null, null,
                AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada("Política", TipoRegra.LIMITE_TOKENS_SAIDA, null, "model", 10, null, null,
                AGORA, null, Status.ATIVA));
        assertInvalid(new Entrada("Política", TipoRegra.LIMITE_TOKENS_SAIDA, "bad\0tool", "model", 10,
                null, null, AGORA, null, Status.ATIVA));
    }

    @Test
    void rejeitaParametrosIncompativeisComCadaTipoDeRegra() {
        assertInvalid(entrada(TipoRegra.LIMITE_TOKENS_SAIDA, 0, null, null));
        assertInvalid(entrada(TipoRegra.LIMITE_TOKENS_SAIDA, 10, BigDecimal.ONE, null));
        assertInvalid(entrada(TipoRegra.LIMITE_CUSTO_ESTIMADO_USD, null, null, null));
        assertInvalid(entrada(TipoRegra.LIMITE_CUSTO_ESTIMADO_USD, null, BigDecimal.valueOf(-1), null));
        assertInvalid(entrada(TipoRegra.CATEGORIA_RISCO_BLOQUEADA, null, null, null));
        assertInvalid(entrada(TipoRegra.CATEGORIA_RISCO_BLOQUEADA, 1, null, CategoriaRiscoPolitica.ALTO));
    }

    private Entrada entrada(
            TipoRegra tipo, Integer tokens, BigDecimal custo, CategoriaRiscoPolitica risco
    ) {
        return new Entrada("Política", tipo, null, null, tokens, custo, risco, AGORA, null, Status.ATIVA);
    }

    private void assertValid(Entrada entrada) {
        assertThatThrownBy(() -> service.criar("empresa", entrada))
                .isInstanceOf(PoliticaNaoEncontradaException.class);
    }

    private void assertInvalid(Entrada entrada) {
        assertThatThrownBy(() -> service.criar("empresa", entrada))
                .isInstanceOf(PoliticaInvalidaException.class);
    }
}
