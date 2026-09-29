package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class MetadadoUsoIaValidacaoTests {
    private static final UUID ID=UUID.fromString("00000000-0000-0000-0000-000000000001");
    private MetadadoUsoIa metadado(String tenant, Long entrada, Long saida, BigDecimal custo, BigDecimal latencia,
                                  Status status, String erro, String codigo, CategoriaRisco risco, String externo) {
        return new MetadadoUsoIa(ID,Instant.EPOCH,tenant,"u","p","m",entrada,saida,custo,latencia,status,erro,codigo,risco,externo);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" ", "bad\nid"})
    void exigeTenantValido(String tenant) {
        assertThatThrownBy(() -> metadado(tenant,null,null,null,BigDecimal.ZERO,Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void rejeitaIdentidadeAusenteETenantLongo() {
        assertThatThrownBy(() -> new MetadadoUsoIa(null,Instant.EPOCH,"t","u","p","m",null,null,null,null,Status.ERRO,"erro",null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MetadadoUsoIa(ID,null,"t","u","p","m",null,null,null,null,Status.ERRO,"erro",null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("x".repeat(65),null,null,null,null,Status.ERRO,"erro",null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(strings={"-1","0.000000001"})
    void rejeitaCustoNegativoOuPrecisaoExcessiva(String custo) {
        assertThatThrownBy(() -> metadado("t",null,null,new BigDecimal(custo),BigDecimal.ZERO,Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(strings={"-1","0.0001"})
    void rejeitaLatenciaNegativaOuPrecisaoExcessiva(String latencia) {
        assertThatThrownBy(() -> metadado("t",null,null,null,new BigDecimal(latencia),Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void rejeitaTokensNegativos() {
        assertThatThrownBy(() -> metadado("t",-1L,null,null,BigDecimal.ZERO,Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,-1L,null,BigDecimal.ZERO,Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void exigeCamposCoerentesComStatus() {
        assertThatThrownBy(() -> metadado("t",null,null,null,null,null,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,null,null,null,Status.CONCLUIDA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,null,null,null,Status.BLOQUEADA,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,null,null,null,Status.ERRO,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,null,null,BigDecimal.ZERO,Status.CONCLUIDA,"erro",null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metadado("t",null,null,null,BigDecimal.ZERO,Status.CONCLUIDA,null,"codigo",null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(metadado("t",null,null,null,null,Status.BLOQUEADA,null,null,CategoriaRisco.ALTO,null).status()).isEqualTo(Status.BLOQUEADA);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" ","texto sensivel","a\nb"})
    void descartaIdentificadoresExternosNaoTecnicos(String identificador) {
        var m=metadado(" t ",null,null,null,null,Status.ERRO," timeout ",identificador,null,identificador);
        assertThat(m.tenantId()).isEqualTo("t");
        assertThat(m.tipoErro()).isEqualTo("timeout");
        assertThat(m.codigoErro()).isNull();
        assertThat(m.requisicaoExternaId()).isNull();
    }
    @Test void limitaIdentificadoresTecnicosEPermitePrecisaoNormalizada() {
        var m=metadado("t",0L,0L,new BigDecimal("0.100000000"),new BigDecimal("0.1000"),Status.ERRO,"erro","x".repeat(101),null,"x".repeat(513));
        assertThat(m.codigoErro()).isNull();
        assertThat(m.requisicaoExternaId()).isNull();
        var valido=metadado("t",0L,0L,null,null,Status.ERRO,"erro"," code-1 ",null," req_1 ");
        assertThat(valido.codigoErro()).isEqualTo("code-1");
        assertThat(valido.requisicaoExternaId()).isEqualTo("req_1");
    }
}
