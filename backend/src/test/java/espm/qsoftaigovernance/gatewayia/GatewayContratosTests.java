package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.domain.*;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.*;

class GatewayContratosTests {
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" ", "bad\nmodel", "x!"})
    void rejeitaModeloObrigatorioInvalido(String modelo) {
        assertThatThrownBy(() -> SolicitacaoIa.normalizarModeloObrigatorio(modelo)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" "})
    void rejeitaPromptVazio(String texto) {
        assertThatThrownBy(() -> new SolicitacaoIa(null,texto,1)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(ints={0,-1})
    void rejeitaLimiteDeTokensNaoPositivo(int n) {
        assertThatThrownBy(() -> new SolicitacaoIa(null,"prompt",n)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void normalizaIdentificadoresSemAlterarPrompt() {
        var s=new SolicitacaoIa(" tool "," model "," modelo "," prompt ",1);
        assertThat(s.ferramentaId()).isEqualTo("tool");
        assertThat(s.modeloId()).isEqualTo("model");
        assertThat(s.modelo()).isEqualTo("modelo");
        assertThat(s.entrada()).isEqualTo(" prompt ");
        assertThat(new SolicitacaoIa(" "," "," ","prompt",1)).extracting(SolicitacaoIa::ferramentaId,SolicitacaoIa::modeloId,SolicitacaoIa::modelo).containsOnlyNulls();
        for(var id: new String[]{"x".repeat(65),"bad\nid"})
            assertThatThrownBy(() -> new SolicitacaoIa(id,"model",null,"prompt",1)).isInstanceOf(IllegalArgumentException.class);
    }
    static Stream<Arguments> tokensInvalidos() {
        return Stream.of(Arguments.of(-1L,null,null),Arguments.of(null,-1L,null),Arguments.of(null,null,-1L),
                Arguments.of(3L,null,2L),Arguments.of(null,3L,2L),Arguments.of(2L,2L,3L));
    }
    @ParameterizedTest @MethodSource("tokensInvalidos")
    void rejeitaTokensNegativosOuTotaisInconsistentes(Long e,Long s,Long t) {
        assertThatThrownBy(() -> new UsoTokens(e,s,t)).isInstanceOf(IllegalArgumentException.class);
    }
    static Stream<Arguments> tokensValidos() {
        return Stream.of(Arguments.of(null,null,null),Arguments.of(1L,null,null),Arguments.of(null,1L,null),
                Arguments.of(null,null,2L),Arguments.of(1L,null,1L),Arguments.of(null,1L,1L),Arguments.of(1L,1L,2L),Arguments.of(0L,0L,0L));
    }
    @ParameterizedTest @MethodSource("tokensValidos")
    void aceitaContadoresParciaisSemInventarValores(Long e,Long s,Long t) {
        assertThat(new UsoTokens(e,s,t)).extracting(UsoTokens::entrada,UsoTokens::saida,UsoTokens::total).containsExactly(e,s,t);
    }
    static Stream<Arguments> respostasInvalidas() {
        return Stream.of(Arguments.of(null,"r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p"," ","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p","r",null,Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p","r","m",null,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",null,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,null,MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.OUTRO,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.RECUSADA,"texto",MotivoTermino.RECUSA_DO_PROVEDOR,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.RECUSADA,null,MotivoTermino.OUTRO,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.INCOMPLETA,null,MotivoTermino.NAO_APLICAVEL,Duration.ZERO,null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,null,null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ofMillis(-1),null),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,new BigDecimal("-1")),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,new BigDecimal("0.000000001")),
                Arguments.of("p","r","m",Resultado.CONCLUIDA,"texto",MotivoTermino.NAO_APLICAVEL,Duration.ZERO,new BigDecimal("100000000000")));
    }
    @ParameterizedTest @MethodSource("respostasInvalidas")
    void rejeitaRespostaInconsistente(String p,String r,String m,Resultado resultado,String texto,MotivoTermino motivo,Duration latencia,BigDecimal custo) {
        assertThatThrownBy(() -> new RespostaIa(p,r,m,resultado,texto,motivo,null,custo,latencia)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void aceitaCustoNoLimiteDePrecisao() {
        var custo=new BigDecimal("99999999999.12345678");
        assertThat(new RespostaIa("p","r","m",Resultado.CONCLUIDA,"ok",MotivoTermino.NAO_APLICAVEL,null,custo,Duration.ZERO).custoUsd()).isEqualByComparingTo(custo);
    }
}
