package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.*;
import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase.Status;
import espm.qsoftaigovernance.gatewayia.infrastructure.persistence.CatalogoModelosJdbcService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class CatalogoModelosJdbcServiceTests {
    @Autowired JdbcTemplate jdbc;
    private CatalogoModelosJdbcService service;
    @BeforeEach void preparar() {
        service=new CatalogoModelosJdbcService(jdbc,Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));
        jdbc.update("INSERT INTO companies VALUES ('CAT-C','Catalogo','TI','Pequena',0)");
        jdbc.update("INSERT INTO ai_tools VALUES ('CAT-T','Catalogo tool','openai','Assistente','Corporativa')");
        jdbc.update("INSERT INTO ai_models VALUES ('CAT-M','CAT-T','modelo','GPT',1,1)");
    }
    @Test void exigeExistenciaDeEmpresaEModelo() {
        assertThatThrownBy(() -> service.cadastrar("CAT-C","CAT-T","AUSENTE",Status.AUTORIZADO)).isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
        assertThatThrownBy(() -> service.cadastrar("AUSENTE","CAT-T","CAT-M",Status.AUTORIZADO)).isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
        assertThatThrownBy(() -> service.atualizar("CAT-C","CAT-T","CAT-M",Status.AUTORIZADO)).isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
    }
    @ParameterizedTest @ValueSource(strings={"ENTRADA","SAIDA","AMBOS","NENHUM"})
    void informaDisponibilidadeDosPrecosSemSubstituirAusenciaPorZero(String caso) {
        boolean entrada=caso.equals("ENTRADA")||caso.equals("AMBOS");
        boolean saida=caso.equals("SAIDA")||caso.equals("AMBOS");
        jdbc.update("UPDATE ai_models SET input_price_usd_per_1k_tokens=?,output_price_usd_per_1k_tokens=? WHERE model_id='CAT-M'",entrada?1:null,saida?1:null);
        var modelo=service.cadastrar("CAT-C","CAT-T","CAT-M",Status.AUTORIZADO);
        assertThat(modelo.precoEntradaDisponivel()).isEqualTo(entrada);
        assertThat(modelo.precoSaidaDisponivel()).isEqualTo(saida);
        assertThat(modelo.orientacaoCustoDisponivel()).isEqualTo(entrada&&saida);
        assertThat(modelo.atualizadoEm()).isEqualTo(Instant.EPOCH);
        if(!entrada) assertThat(modelo.precoEntradaUsdPorMilTokens()).isNull();
        if(!saida) assertThat(modelo.precoSaidaUsdPorMilTokens()).isNull();
    }
    @Test void autorizacaoConsideraProvedorModeloEStatus() {
        service.cadastrar("CAT-C","CAT-T","CAT-M",Status.AUTORIZADO);
        assertThatCode(() -> service.exigirAutorizado("CAT-C","CAT-T","CAT-M","OPENAI","modelo")).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.exigirAutorizado("CAT-C","CAT-T","CAT-M","outro","modelo")).isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
        assertThatThrownBy(() -> service.exigirAutorizado("CAT-C","CAT-T","CAT-M","openai","outro")).isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
        service.atualizar("CAT-C","CAT-T","CAT-M",Status.BLOQUEADO);
        assertThatThrownBy(() -> service.exigirAutorizado("CAT-C","CAT-T","CAT-M","openai","modelo")).isInstanceOf(ModeloNaoAutorizadoException.class);
    }
}
