package espm.qsoftaigovernance.gatewayia;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.gatewayia.application.*;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.*;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.gatewayia.infrastructure.persistence.*;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class PoliticasIaJdbcServiceTests {
    @Autowired JdbcTemplate jdbc;
    private static final Instant AGORA = Instant.parse("2026-09-01T12:00:00Z");
    private PoliticasIaJdbcService service;
    private SimpleMeterRegistry registry;
    @BeforeEach void preparar() {
        registry = new SimpleMeterRegistry();
        var clock = Clock.fixed(AGORA, ZoneOffset.UTC);
        service = new PoliticasIaJdbcService(jdbc, clock, new AlertaGovernancaJdbcService(jdbc, clock, new MetricasOperacionais(registry)));
        jdbc.update("INSERT INTO companies VALUES ('POL-C', 'Politicas', 'TI', 'Pequena', 1)");
        jdbc.update("INSERT INTO companies VALUES ('POL-OUTRA', 'Outra', 'TI', 'Pequena', 0)");
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES ('POL-D', 'POL-C', 'TI', 'ti')");
        jdbc.update("INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active) VALUES ('POL-E', 'POL-C', 'POL-D', ?, 'Pleno', DATE '2026-01-01', 'CC', true)", paraEmpresa(jdbc, "POL-C"));
        jdbc.update("INSERT INTO auth_users (user_id,company_id,email_normalized,password_hash,active,access_role) VALUES ('POL-E','POL-C','policy@example.com','test-only',true,'COLLABORATOR')");
        jdbc.update("INSERT INTO ai_tools VALUES ('POL-T', 'Politicas tool', 'openai', 'Assistente', 'Corporativa')");
        jdbc.update("INSERT INTO ai_models VALUES ('POL-M', 'POL-T', 'modelo-policy', 'GPT', 1, 1)");
    }
    @AfterEach void fecharRegistry() { registry.close(); }
    private Entrada entrada(TipoRegra tipo, Integer tokens, BigDecimal custo, CategoriaRiscoPolitica risco) {
        return new Entrada(" Politica ", tipo, null, null, tokens, custo, risco, AGORA.minusSeconds(10), null, Status.ATIVA);
    }
    private SolicitacaoIa pedido(int tokens) { return new SolicitacaoIa("POL-T", "POL-M", "modelo-policy", "abcd", tokens); }
    private ContextoUsoIa contexto(CategoriaRisco risco) { return new ContextoUsoIa("POL-C", "POL-E", risco); }

    @Test void criaAtualizaConsultaEIsolaEmpresas() {
        var p = service.criar("POL-C", entrada(TipoRegra.LIMITE_TOKENS_SAIDA, 10, null, null));
        assertThat(p.nome()).isEqualTo("Politica");
        assertThat(p.atualizadoEm()).isEqualTo(AGORA);
        assertThat(service.listar("POL-C")).containsExactly(p);
        assertThat(service.consultar("POL-OUTRA", p.id())).isEmpty();
        assertThat(service.listar("POL-OUTRA")).isEmpty();
        var nova = new Entrada("Nova", TipoRegra.CATEGORIA_RISCO_BLOQUEADA, " POL-T ", " POL-M ", null, null, CategoriaRiscoPolitica.ALTO, AGORA, AGORA.plusSeconds(1), Status.INATIVA);
        assertThat(service.atualizar("POL-C",p.id(),nova)).extracting(Politica::nome,Politica::ferramentaId,Politica::fimVigencia).containsExactly("Nova","POL-T",AGORA.plusSeconds(1));
        assertThatThrownBy(() -> service.atualizar("POL-OUTRA",p.id(),nova)).isInstanceOf(PoliticaNaoEncontradaException.class);
        var inexistente = new Entrada("Nova", TipoRegra.LIMITE_TOKENS_SAIDA, "NAO-EXISTE", "MODELO", 10, null, null, AGORA, null, Status.ATIVA);
        assertThatThrownBy(() -> service.criar("POL-C",inexistente)).isInstanceOf(PoliticaInvalidaException.class);
    }
    @ParameterizedTest @ValueSource(ints={9,10,11})
    void limiteDeTokensPermiteIgualdadeEBloqueiaExcesso(int tokens) {
        service.criar("POL-C",entrada(TipoRegra.LIMITE_TOKENS_SAIDA,10,null,null));
        if(tokens>10) {
            assertThatThrownBy(() -> service.avaliar(contexto(null),pedido(tokens))).isInstanceOf(PoliticaVioladaException.class);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_governance_alerts WHERE company_id='POL-C' AND category='LIMITE_TOKENS'",Integer.class)).isEqualTo(1);
        } else assertThatCode(() -> service.avaliar(contexto(null),pedido(tokens))).doesNotThrowAnyException();
    }
    @ParameterizedTest @NullSource @EnumSource(CategoriaRisco.class)
    void bloqueiaSomenteCategoriaConfigurada(CategoriaRisco risco) {
        service.criar("POL-C",entrada(TipoRegra.CATEGORIA_RISCO_BLOQUEADA,null,null,CategoriaRiscoPolitica.ALTO));
        if(risco==CategoriaRisco.ALTO) assertThatThrownBy(() -> service.avaliar(contexto(risco),pedido(10))).isInstanceOf(PoliticaVioladaException.class);
        else assertThatCode(() -> service.avaliar(contexto(risco),pedido(10))).doesNotThrowAnyException();
    }
    @ParameterizedTest @ValueSource(strings={"0.010","0.011","0.012"})
    void comparaCustoIncluindoIgualdade(String limite) {
        var custo=new BigDecimal(limite);
        service.criar("POL-C",entrada(TipoRegra.LIMITE_CUSTO_ESTIMADO_USD,null,custo,null));
        if(custo.compareTo(new BigDecimal("0.011"))<0) assertThatThrownBy(() -> service.avaliar(contexto(null),pedido(10))).isInstanceOf(PoliticaVioladaException.class);
        else assertThatCode(() -> service.avaliar(contexto(null),pedido(10))).doesNotThrowAnyException();
    }
    @ParameterizedTest @ValueSource(strings={"SEM-FERRAMENTA","SEM-MODELO","INEXISTENTE","ENTRADA-NULA","SAIDA-NULA"})
    void custoDesconhecidoBloqueiaPorSeguranca(String caso) {
        service.criar("POL-C",entrada(TipoRegra.LIMITE_CUSTO_ESTIMADO_USD,null,BigDecimal.ONE,null));
        if(caso.equals("ENTRADA-NULA")) jdbc.update("UPDATE ai_models SET input_price_usd_per_1k_tokens=NULL WHERE model_id='POL-M'");
        if(caso.equals("SAIDA-NULA")) jdbc.update("UPDATE ai_models SET output_price_usd_per_1k_tokens=NULL WHERE model_id='POL-M'");
        var s=new SolicitacaoIa(caso.equals("SEM-FERRAMENTA")?null:"POL-T",caso.equals("SEM-MODELO")?null:caso.equals("INEXISTENTE")?"OUTRO":"POL-M","modelo-policy","abcd",10);
        assertThatThrownBy(() -> service.avaliar(contexto(null),s)).isInstanceOf(PoliticaVioladaException.class);
    }
    @ParameterizedTest @ValueSource(strings={"INATIVA","FUTURA","EXPIRADA","OUTRO-MODELO"})
    void ignoraPoliticasForaDoEscopo(String caso) {
        var p=new Entrada("Escopo",TipoRegra.LIMITE_TOKENS_SAIDA,caso.equals("OUTRO-MODELO")?"POL-T":null,caso.equals("OUTRO-MODELO")?"POL-M":null,1,null,null,caso.equals("FUTURA")?AGORA.plusSeconds(1):AGORA.minusSeconds(10),caso.equals("EXPIRADA")?AGORA:null,caso.equals("INATIVA")?Status.INATIVA:Status.ATIVA);
        service.criar("POL-C",p);
        var s=caso.equals("OUTRO-MODELO")?new SolicitacaoIa(null,"abcd",10):pedido(10);
        assertThatCode(() -> service.avaliar(contexto(null),s)).doesNotThrowAnyException();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_governance_alerts WHERE company_id='POL-C'",Integer.class)).isZero();
    }
    @ParameterizedTest @NullSource @ValueSource(strings={"", " ", "invalid\u0000identifier"})
    void rejeitaIdentificadoresInvalidos(String id) {
        assertThatThrownBy(() -> service.listar(id)).isInstanceOf(PoliticaInvalidaException.class);
        assertThatThrownBy(() -> service.consultar("POL-C",id)).isInstanceOf(PoliticaInvalidaException.class);
    }
    @ParameterizedTest(name = "{1}")
    @CsvSource({"0,entrada ausente", "1,nome ausente", "2,nome vazio", "3,nome longo",
            "4,tipo ausente", "5,inicio ausente", "6,status ausente", "7,vigencia vazia",
            "8,vigencia invertida", "9,ferramenta sem modelo", "10,modelo sem ferramenta",
            "11,identificador malformado", "12,limite de tokens ausente", "13,limite de tokens zero",
            "14,tokens com custo", "15,tokens com risco", "16,limite de custo ausente",
            "17,custo negativo", "18,custo com tokens", "19,custo com risco",
            "20,categoria de risco ausente", "21,risco com tokens", "22,risco com custo"})
    void rejeitaCombinacoesInvalidas(int caso, String descricao) {
        var tipo=caso>=16&&caso<=19?TipoRegra.LIMITE_CUSTO_ESTIMADO_USD:caso>=20?TipoRegra.CATEGORIA_RISCO_BLOQUEADA:TipoRegra.LIMITE_TOKENS_SAIDA;
        String nome=switch(caso){case 1->null;case 2->" ";case 3->"x".repeat(151);default->"Teste";};
        Integer tokens = 10;
        if(caso==12 || caso>=16) tokens=null;
        if(caso==13) tokens=0;
        if(caso==18 || caso==21) tokens=1;
        var e=new Entrada(nome,caso==4?null:tipo,caso==9||caso==11?"POL-T":null,caso==10?"POL-M":caso==11?"bad\u0000model":null,
                tokens,
                caso==14||caso==22?BigDecimal.ONE:caso>=16&&caso<=19?(caso==16?null:caso==17?BigDecimal.valueOf(-1):BigDecimal.ONE):null,
                caso==15||caso==19||caso==21||caso==22?CategoriaRiscoPolitica.ALTO:null,
                caso==5?null:AGORA,caso==7?AGORA:caso==8?AGORA.minusSeconds(1):null,caso==6?null:Status.ATIVA);
        assertThatThrownBy(() -> service.criar("POL-C",caso==0?null:e)).as(descricao).isInstanceOf(PoliticaInvalidaException.class);
    }
}
