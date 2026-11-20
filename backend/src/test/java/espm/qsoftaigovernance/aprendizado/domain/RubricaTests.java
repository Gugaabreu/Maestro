package espm.qsoftaigovernance.aprendizado.domain;

import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.AUSENCIA_DE_PADRAO;
import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.CONTAGEM_MINIMA;
import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.EXTENSAO;
import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.PRESENCA_DE_EXPRESSAO;
import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.PRESENCA_DE_MARCADOR;
import static espm.qsoftaigovernance.aprendizado.domain.Rubrica.Tipo.PRESENCA_DE_TERMOS;
import static org.assertj.core.api.Assertions.assertThat;

import espm.qsoftaigovernance.aprendizado.domain.Rubrica.Criterio;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica.Padrao;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica.Verificacao;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RubricaTests {
    private static final String MARCADOR = "[CLIENTE_FICTICIO]";
    private static final String SEGUNDO_MARCADOR = "[PEDIDO_FICTICIO]";
    private static final String ENUNCIADO = "Classifique a reclamação de " + MARCADOR + " ligada a " + SEGUNDO_MARCADOR;
    private static final String FORMATO = "Indique o formato.";
    private static final String PRIVACIDADE = "Troque dados pessoais por marcadores fictícios.";

    @Test
    void aprovaExercicioQueCumpreAsSeisVerificacoesComCaixaEAcentuacaoDiferentes() {
        var resultado = rubrica().avaliar(
                "CLASSIFIQUE A RECLAMACAO DE [cliente_ficticio]. FORMATO: JSON. [EXEMPLO] [exémplo]"
        );

        assertThat(resultado.aprovado()).isTrue();
        assertThat(resultado.atendidos()).containsExactly("PRIVACIDADE", "MARCADOR", "TERMOS", "FORMATO", "EXEMPLOS", "EXTENSAO");
        assertThat(resultado.naoAtendidos()).isEmpty();
        assertThat(resultado.feedback()).isEmpty();
    }

    @Test
    void criterioOpcionalDeFormatoAcrescentaFeedbackSemReprovar() {
        var rubrica = rubrica();
        var resultado = rubrica.avaliar("Classifique a reclamação de " + MARCADOR + ". [EXEMPLO] [EXEMPLO]");

        assertThat(resultado.aprovado()).isTrue();
        assertThat(resultado.naoAtendidos()).containsExactly("FORMATO");
        assertThat(resultado.feedback()).containsExactly(FORMATO);
        assertThat(rubrica.feedbackPara(resultado.naoAtendidos())).containsExactly(FORMATO);
    }

    @Test
    void termosRepetidosEUmSoExemploNaoCompletamOsMinimos() {
        var resultado = rubrica().avaliar("Classifique classifique " + MARCADOR + ". Formato: JSON. [EXEMPLO]");

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.naoAtendidos()).containsExactly("TERMOS", "EXEMPLOS");
    }

    @Test
    void registraAusenciaDoMarcadorEExcessoNaExtensao() {
        var rubrica = rubrica();
        var resultado = rubrica.avaliar("Classifique a reclamação. Formato: JSON. [EXEMPLO] [EXEMPLO] " + "A".repeat(250));

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.naoAtendidos()).containsExactly("MARCADOR", "EXTENSAO");
        assertThat(rubrica.avaliar("breve").naoAtendidos()).contains("EXTENSAO");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "000.000.000-00", "00.000.000/0000-00", "teste@example.invalid", "(00) 00000-0000", "0000 0000 0000 0000"
    })
    void reprovaPadraoDeDadoPessoalERetornaSomenteFeedbackCurado(String dado) {
        var resultado = rubrica().avaliar(
                "Classifique a reclamação de " + MARCADOR + ". Formato: JSON. [EXEMPLO] [EXEMPLO] " + dado
        );

        assertThat(resultado.aprovado()).isFalse();
        assertThat(resultado.naoAtendidos()).containsExactly("PRIVACIDADE");
        assertThat(resultado.feedback()).containsExactly(PRIVACIDADE);
    }

    @Test
    void exigeTodosOsMarcadoresETermosNoEnunciadoParaPublicacao() {
        var rubrica = rubrica();

        assertThat(rubrica.compativelCom("CLASSIFIQUE A RECLAMACAO DE [cliente_ficticio] LIGADA A [pedido_ficticio]"))
                .isTrue();
        assertThat(rubrica.compativelCom(ENUNCIADO.replace(SEGUNDO_MARCADOR, ""))).isFalse();
        assertThat(rubrica.compativelCom(ENUNCIADO.replace("reclamação", "caso"))).isFalse();
    }

    @Test
    void impedePublicacaoSemMarcadoresTermosOuCriteriosObrigatorios() {
        var rubrica = rubrica();
        var apenasOpcional = rubrica.criterios().stream().filter(criterio -> !criterio.obrigatorio()).toList();

        assertThat(new Rubrica(List.of(), rubrica.termosChave(), rubrica.criterios()).compativelCom(ENUNCIADO)).isFalse();
        assertThat(new Rubrica(rubrica.marcadoresObrigatorios(), List.of(), rubrica.criterios()).compativelCom(ENUNCIADO))
                .isFalse();
        assertThat(new Rubrica(rubrica.marcadoresObrigatorios(), rubrica.termosChave(), apenasOpcional)
                .compativelCom(ENUNCIADO)).isFalse();
    }

    private static Rubrica rubrica() {
        return new Rubrica(List.of(MARCADOR, SEGUNDO_MARCADOR), List.of("classifique", "reclamação"), List.of(
                new Criterio("PRIVACIDADE", "PRIVACIDADE", true, new Verificacao(AUSENCIA_DE_PADRAO, List.of(Padrao.values()),
                        null, null, null, null, null, null, null), PRIVACIDADE),
                new Criterio("MARCADOR", "MARCADOR", true, new Verificacao(PRESENCA_DE_MARCADOR, null,
                        List.of(MARCADOR, SEGUNDO_MARCADOR), null, null, null, null, null, null), "Inclua um marcador."),
                new Criterio("TERMOS", "TERMOS", true, new Verificacao(PRESENCA_DE_TERMOS, null,
                        null, List.of("classifique", "reclamação"), 2, null, null, null, null), "Explicite a tarefa."),
                new Criterio("FORMATO", "FORMATO", false, new Verificacao(PRESENCA_DE_EXPRESSAO, null,
                        null, null, null, List.of("Formato: JSON", "Formato: tabela"), null, null, null), FORMATO),
                new Criterio("EXEMPLOS", "EXEMPLOS", true, new Verificacao(CONTAGEM_MINIMA, null,
                        null, null, 2, null, "[EXEMPLO]", null, null), "Inclua dois exemplos."),
                new Criterio("EXTENSAO", "EXTENSAO", true, new Verificacao(EXTENSAO, null,
                        null, null, null, null, null, 20, 200), "Use entre 20 e 200 caracteres.")
        ));
    }
}
