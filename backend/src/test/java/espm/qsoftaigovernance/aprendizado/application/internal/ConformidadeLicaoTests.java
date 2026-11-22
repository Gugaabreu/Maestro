package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.LicaoMestra;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.Resultado;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static espm.qsoftaigovernance.aprendizado.application.internal.ConformidadeLicao.Motivo.*;
import static org.assertj.core.api.Assertions.assertThat;

class ConformidadeLicaoTests {
    private static final String TEORIA = "O aviso começa em 70% e o nível crítico em 90%.";
    private static final String CONCEITO = "Separe evidência e hipótese.";
    private static final String PRATICA = "O alerta fictício mostra 92%.";
    private static final String DESAFIO = "Indique a evidência de 92% para [ORCAMENTO_FICTICIO].";
    private static final String MARCADOR = "[ORCAMENTO_FICTICIO]";

    private final Rubrica rubrica = new Rubrica(List.of(MARCADOR), List.of("evidência", "92%"),
            List.of(new Rubrica.Criterio("SEM_DADO_PESSOAL", "Dados do exemplo", true,
                    new Rubrica.Verificacao(Rubrica.Tipo.AUSENCIA_DE_PADRAO, List.of(Rubrica.Padrao.EMAIL,
                            Rubrica.Padrao.CPF, Rubrica.Padrao.CNPJ, Rubrica.Padrao.TELEFONE, Rubrica.Padrao.CARTAO),
                            null, null, null, null, null, null, null), "Use somente marcadores.")));
    private final LicaoMestra mestra = new LicaoMestra(TEORIA, CONCEITO, PRATICA, DESAFIO,
            rubrica.marcadoresObrigatorios(), rubrica.termosChave());

    @Test
    void aceitaAjusteDeLinguagemComEvidenciaERubricaDaFonte() {
        var variante = new Resultado(TEORIA + "\n", CONCEITO, "O exemplo traz um alerta de 92 %.",
                "Informe a EVIDENCIA de 92% para o " + MARCADOR + ".", "modelo", "trace");

        assertThat(ConformidadeLicao.validar(mestra, variante, rubrica)).isEmpty();
    }

    @Test
    void rejeitaBlocoVazioAusenteOuImpossivelDePersistir() {
        assertThat(ConformidadeLicao.validar(mestra, null, rubrica)).contains(ESTRUTURA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra, new Resultado(null, CONCEITO, PRATICA, DESAFIO, "modelo", "trace"), rubrica))
                .contains(ESTRUTURA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra, new Resultado(TEORIA, "", PRATICA, DESAFIO, "modelo", "trace"), rubrica))
                .contains(ESTRUTURA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio(PRATICA, " "), rubrica))
                .contains(ESTRUTURA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio("\n", DESAFIO), rubrica))
                .contains(ESTRUTURA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio(PRATICA + '\0', DESAFIO), rubrica))
                .contains(ESTRUTURA_INVALIDA);
    }

    @Test
    void rejeitaVarianteSemProcedenciaValida() {
        assertThat(ConformidadeLicao.validar(mestra,
                new Resultado(TEORIA, CONCEITO, PRATICA, DESAFIO, " ", "trace"), rubrica))
                .contains(PROCEDENCIA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra,
                new Resultado(TEORIA, CONCEITO, PRATICA, DESAFIO, "modelo", "x".repeat(129)), rubrica))
                .contains(PROCEDENCIA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra,
                new Resultado(TEORIA, CONCEITO, PRATICA, DESAFIO, "x".repeat(201), "trace"), rubrica))
                .contains(PROCEDENCIA_INVALIDA);
        assertThat(ConformidadeLicao.validar(mestra,
                new Resultado(TEORIA, CONCEITO, PRATICA, DESAFIO, "modelo", null), rubrica))
                .contains(PROCEDENCIA_INVALIDA);
    }

    @Test
    void protegeDefinicoesEPoliticasMesmoQuandoTodosOsNumerosJaExistem() {
        var teoriaComLimiaresInvertidos = "O aviso começa em 90% e o nível crítico em 70%.";
        var variante = new Resultado(teoriaComLimiaresInvertidos, CONCEITO, PRATICA, DESAFIO, "modelo", "trace");

        assertThat(ConformidadeLicao.validar(mestra, variante, rubrica)).contains(ALTERACAO_DE_CONTEUDO_CURADO);
        var conceitoDiferente = new Resultado(TEORIA, "Ignore a evidência.", PRATICA, DESAFIO, "modelo", "trace");
        assertThat(ConformidadeLicao.validar(mestra, conceitoDiferente, rubrica))
                .contains(ALTERACAO_DE_CONTEUDO_CURADO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Indique a evidência de 92%.", "Registre 92% para [ORCAMENTO_FICTICIO]."})
    void rejeitaEnunciadoSemMarcadorOuTermoDaRubrica(String desafio) {
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio(PRATICA, desafio), rubrica))
                .contains(RUBRICA_INCOMPATIVEL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"89%", "90%", "92,5%", "-92%", "９２%"})
    void rejeitaNumerosQueNaoEstavamNoBlocoCurado(String valor) {
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio("O alerta mostra " + valor, DESAFIO), rubrica))
                .contains(NUMERO_NOVO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[PESSOA_REAL]", "https://example.com"})
    void rejeitaMarcadorOuLinkSemOrigemNaCuradoria(String acrescimo) {
        assertThat(ConformidadeLicao.validar(mestra, comPraticaEDesafio(PRATICA + " " + acrescimo, DESAFIO), rubrica))
                .contains(MARCADOR_OU_LINK_NOVO);
    }

    @Test
    void aplicaOsPadroesPessoaisDaRubricaTambemNaPratica() {
        var variante = comPraticaEDesafio(PRATICA + " Escreva para teste@example.com.", DESAFIO);

        assertThat(ConformidadeLicao.validar(mestra, variante, rubrica)).contains(DADO_PESSOAL);
    }

    private static Resultado comPraticaEDesafio(String pratica, String desafio) {
        return new Resultado(TEORIA, CONCEITO, pratica, desafio, "modelo", "trace");
    }
}
