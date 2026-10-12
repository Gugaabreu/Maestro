package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.ingestao.application.NormalizadorBaseTratada;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class NormalizadorBaseTratadaTests {

    @Test
    void converteSentinelasEmAusenciaDeInformacao() {
        assertThat(NormalizadorBaseTratada.normalizarLatenciaMs("-1")).isNull();
        assertThat(NormalizadorBaseTratada.normalizarLatenciaMs(" ")).isNull();
        assertThat(NormalizadorBaseTratada.normalizarModeloFaturamentoId("Nao_Especificado"))
                .isNull();
        assertThat(NormalizadorBaseTratada.normalizarCentroCusto("Nao_Atribuido")).isNull();
        assertThat(NormalizadorBaseTratada.normalizarCentroCusto("")).isNull();
    }

    @Test
    void preservaValoresValidosERejeitaMetricasNegativas() {
        assertThat(NormalizadorBaseTratada.normalizarLatenciaMs("19.875"))
                .isEqualByComparingTo("19.875");
        assertThat(NormalizadorBaseTratada.normalizarModeloFaturamentoId(" M19 "))
                .isEqualTo("M19");
        assertThat(NormalizadorBaseTratada.normalizarCentroCusto(" CC-C01-D01 "))
                .isEqualTo("CC-C01-D01");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarLatenciaMs("-2"))
                .withMessage("O valor de latência não pode ser negativo");
    }

    @Test
    void restauraNulosSemConfundirZeroComValorAusente() {
        assertThat(NormalizadorBaseTratada.normalizarPrecoPorMilTokens("0", "Licenca_Fixa"))
                .isNull();
        assertThat(NormalizadorBaseTratada.normalizarPrecoPorMilTokens("0", "Por_Token"))
                .isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(NormalizadorBaseTratada.normalizarNotaTreinamento("0", "Em Andamento"))
                .isNull();
        assertThat(NormalizadorBaseTratada.normalizarNotaTreinamento("0", "Concluido"))
                .isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(NormalizadorBaseTratada.normalizarQuantidadeRevisoes("0", false))
                .isNull();
        assertThat(NormalizadorBaseTratada.normalizarQuantidadeRevisoes("0", true))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void derivaAssinaturaPeloCampoOficial() {
        assertThat(NormalizadorBaseTratada.derivarAssinatura("POR USUÁRIO (ASSINATURA)"))
                .isTrue();
        assertThat(NormalizadorBaseTratada.derivarAssinatura("CONSUMO (PAY-AS-YOU-GO)"))
                .isFalse();
    }

    @Test
    void rejeitaCategoriasDesconhecidasSemPerderInformacaoSilenciosamente() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarNotaTreinamento(
                        "80",
                        "Concluidp"
                ))
                .withMessage("O valor de status de conclusão é inválido: Concluidp");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarPrecoPorMilTokens(
                        "0.01",
                        "Desconhecido"
                ))
                .withMessage("O valor de tipo de cobrança é inválido: Desconhecido");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.derivarAssinatura("Gratuito"))
                .withMessage("O valor de tipo de licenciamento é inválido: Gratuito");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarFaturamento(
                        "M19",
                        "CC-C01-D01",
                        "10.25",
                        "EUR",
                        "10.25"
                ))
                .withMessage("O valor de moeda é inválido: EUR");
    }

    @Test
    void recuperaSemanticaMonetariaDoFaturamentoTratado() {
        var licenca = NormalizadorBaseTratada.normalizarFaturamento(
                "Nao_Especificado",
                "Nao_Atribuido",
                "2782.44",
                "USD",
                "556.488"
        );

        assertThat(licenca.modeloId()).isNull();
        assertThat(licenca.centroCusto()).isNull();
        assertThat(licenca.custoOriginal()).isEqualByComparingTo("2782.44");
        assertThat(licenca.moedaOriginal()).isEqualTo("BRL");
        assertThat(licenca.custoNormalizadoUsd()).isEqualByComparingTo("556.488");

        var consumo = NormalizadorBaseTratada.normalizarFaturamento(
                "M19",
                "CC-C01-D01",
                "10.25",
                "USD",
                "10.25"
        );
        assertThat(consumo.moedaOriginal()).isEqualTo("USD");
        assertThat(consumo.custoNormalizadoUsd()).isEqualByComparingTo("10.25");
    }

    @Test
    void cobreLimitesDaNotaCamposObrigatoriosENumerosInvalidos() {
        assertThat(NormalizadorBaseTratada.normalizarNotaTreinamento("100", "CONCLUIDO"))
                .isEqualByComparingTo("100");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarNotaTreinamento("-0.01", "CONCLUIDO"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarNotaTreinamento("100.01", "CONCLUIDO"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarNotaTreinamento(" ", "CONCLUIDO"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarQuantidadeRevisoes("texto", true));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarPrecoPorMilTokens("-1", "POR_TOKEN"));
    }

    @Test
    void rejeitaCodigosAusentesECanonizaAcentosEEspacos() {
        assertThat(NormalizadorBaseTratada.normalizarNotaTreinamento("80", "concluído"))
                .isEqualByComparingTo("80");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.derivarAssinatura(null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> NormalizadorBaseTratada.normalizarPrecoPorMilTokens("1", " "));
    }
}
