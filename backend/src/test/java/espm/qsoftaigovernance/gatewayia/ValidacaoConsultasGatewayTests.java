package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.*;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase.*;
import espm.qsoftaigovernance.gatewayia.infrastructure.persistence.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ValidacaoConsultasGatewayTests {
    static Stream<Filtro> filtrosInvalidos() {
        return Stream.of(null,new Filtro(null,null,null,null,null,-1,10),new Filtro(null,null,null,null,null,0,0),
                new Filtro(null,null,null,null,null,0,101),new Filtro(Instant.EPOCH.plusSeconds(1),Instant.EPOCH,null,null,null,0,10));
    }
    @ParameterizedTest @MethodSource("filtrosInvalidos")
    void rejeitaFiltroAntesDeConsultarBanco(Filtro filtro) {
        var jdbc=mock(NamedParameterJdbcTemplate.class);
        var service=new AlertasFinOpsJdbcService(jdbc,Clock.systemUTC());
        assertThatThrownBy(() -> service.listar("empresa",null,filtro)).isInstanceOf(AlertaFinOpsInvalidoException.class);
        verifyNoInteractions(jdbc);
    }
    static Stream<AlteracaoEstado> alteracoesInvalidas() {
        return Stream.of(null,new AlteracaoEstado(null,null),new AlteracaoEstado(Status.ABERTO,null),new AlteracaoEstado(Status.RESOLVIDO,"x".repeat(501)));
    }
    @ParameterizedTest @MethodSource("alteracoesInvalidas")
    void rejeitaAlteracaoAntesDeBloquearRegistro(AlteracaoEstado alteracao) {
        var jdbc=mock(NamedParameterJdbcTemplate.class);
        var service=new AlertasFinOpsJdbcService(jdbc,Clock.systemUTC());
        assertThatThrownBy(() -> service.alterarEstado("empresa",null,UUID.randomUUID(),"user",alteracao)).isInstanceOf(AlertaFinOpsInvalidoException.class);
        verifyNoInteractions(jdbc);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings={" "})
    void exigeProvedorEModeloAntesDaConsulta(String invalido) {
        var jdbc=mock(JdbcTemplate.class);
        var service=new CatalogoModelosJdbcService(jdbc,Clock.systemUTC());
        assertThatThrownBy(() -> service.exigirAutorizado("empresa","tool","model",invalido,"modelo")).isInstanceOf(CatalogoInvalidoException.class);
        assertThatThrownBy(() -> service.exigirAutorizado("empresa","tool","model","provedor",invalido)).isInstanceOf(CatalogoInvalidoException.class);
        assertThatThrownBy(() -> service.cadastrar("empresa","tool","model",null)).isInstanceOf(CatalogoInvalidoException.class);
        assertThatThrownBy(() -> service.listar(invalido)).isInstanceOf(CatalogoInvalidoException.class);
        verifyNoInteractions(jdbc);
    }
}
