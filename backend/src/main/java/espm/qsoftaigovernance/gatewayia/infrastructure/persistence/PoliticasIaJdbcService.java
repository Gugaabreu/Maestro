package espm.qsoftaigovernance.gatewayia.infrastructure.persistence;

import espm.qsoftaigovernance.gatewayia.application.*;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PoliticasIaJdbcService implements PoliticasIaUseCase, AvaliadorPoliticasIa {

    private static final String SELECT_BASE = """
            SELECT policy_id, company_id, policy_name, rule_type, ai_tool_id, model_id,
                   max_output_tokens, max_estimated_cost_usd, blocked_risk_category,
                   effective_from, effective_until, policy_status, updated_at
            FROM ai_governance_policies
            """;

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final AlertaGovernancaJdbcService alertas;

    public PoliticasIaJdbcService(JdbcTemplate jdbc, Clock clock, AlertaGovernancaJdbcService alertas) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.alertas = alertas;
    }

    @Override
    @Transactional
    public Politica criar(String empresaId, Entrada entrada) {
        validar(empresaId, entrada);
        var id = UUID.randomUUID().toString();
        inserirOuAtualizar(id, empresaId, entrada, false);
        return consultar(empresaId, id).orElseThrow();
    }

    @Override
    @Transactional
    public Politica atualizar(String empresaId, String politicaId, Entrada entrada) {
        validarId(empresaId);
        validarId(politicaId);
        validar(empresaId, entrada);
        inserirOuAtualizar(politicaId, empresaId, entrada, true);
        return consultar(empresaId, politicaId).orElseThrow();
    }

    private void inserirOuAtualizar(String id, String empresaId, Entrada entrada, boolean atualizar) {
        final int alterados;
        var argumentos = new Object[]{
                entrada.nome().strip(), entrada.tipoRegra().name(), vazioParaNulo(entrada.ferramentaId()),
                vazioParaNulo(entrada.modeloId()), entrada.maximoTokensSaida(), entrada.maximoCustoEstimadoUsd(),
                entrada.categoriaRiscoBloqueada() == null ? null : entrada.categoriaRiscoBloqueada().name(),
                Timestamp.from(entrada.inicioVigencia()),
                entrada.fimVigencia() == null ? null : Timestamp.from(entrada.fimVigencia()),
                entrada.status().name(), Timestamp.from(clock.instant())
        };
        try {
            if (atualizar) {
                alterados = jdbc.update("""
                        UPDATE ai_governance_policies SET policy_name = ?, rule_type = ?, ai_tool_id = ?,
                            model_id = ?, max_output_tokens = ?, max_estimated_cost_usd = ?,
                            blocked_risk_category = ?, effective_from = ?, effective_until = ?,
                            policy_status = ?, updated_at = ?
                        WHERE company_id = ? AND policy_id = ?
                        """, concatenar(argumentos, empresaId, id));
            } else {
                alterados = jdbc.update("""
                        INSERT INTO ai_governance_policies (policy_id, company_id, policy_name, rule_type,
                            ai_tool_id, model_id, max_output_tokens, max_estimated_cost_usd,
                            blocked_risk_category, effective_from, effective_until, policy_status, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, concatenar(new Object[]{id, empresaId}, argumentos));
            }
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            throw new PoliticaInvalidaException();
        }
        if (alterados == 0) throw new PoliticaNaoEncontradaException();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Politica> listar(String empresaId) {
        validarId(empresaId);
        return jdbc.query(SELECT_BASE + " WHERE company_id = ? ORDER BY policy_name, policy_id",
                PoliticasIaJdbcService::mapear, empresaId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Politica> consultar(String empresaId, String politicaId) {
        validarId(empresaId);
        validarId(politicaId);
        return jdbc.query(SELECT_BASE + " WHERE company_id = ? AND policy_id = ?",
                PoliticasIaJdbcService::mapear, empresaId, politicaId).stream().findFirst();
    }

    @Override
    @Transactional
    public void avaliar(ContextoUsoIa contexto, SolicitacaoIa solicitacao) {
        var agora = Timestamp.from(clock.instant());
        var politicas = jdbc.query(SELECT_BASE + """
                WHERE company_id = ? AND policy_status = 'ATIVA'
                  AND effective_from <= ? AND (effective_until IS NULL OR effective_until > ?)
                  AND (ai_tool_id IS NULL OR (ai_tool_id = ? AND model_id = ?))
                ORDER BY CASE WHEN ai_tool_id IS NULL THEN 1 ELSE 0 END, policy_id
                """, PoliticasIaJdbcService::mapear, contexto.tenantId(), agora, agora,
                solicitacao.ferramentaId(), solicitacao.modeloId());
        for (var politica : politicas) {
            var violacao = violacao(politica, contexto, solicitacao);
            if (violacao != null) {
                alertas.registrarPolitica(contexto, politica.id(), violacao.categoria(), violacao.regra(), solicitacao);
                throw new PoliticaVioladaException(politica.id(), violacao.categoria(), violacao.regra());
            }
        }
    }

    private Violacao violacao(Politica politica, ContextoUsoIa contexto, SolicitacaoIa solicitacao) {
        return switch (politica.tipoRegra()) {
            case LIMITE_TOKENS_SAIDA -> solicitacao.maximoTokensSaida() > politica.maximoTokensSaida()
                    ? new Violacao("LIMITE_TOKENS", "Máximo de tokens de saída excedido") : null;
            case CATEGORIA_RISCO_BLOQUEADA -> contexto.categoriaRisco() != null
                    && contexto.categoriaRisco().name().equals(politica.categoriaRiscoBloqueada().name())
                    ? new Violacao("RISCO_BLOQUEADO", "Categoria de risco bloqueada") : null;
            case LIMITE_CUSTO_ESTIMADO_USD -> {
                var custo = custoEstimado(solicitacao);
                if (custo.isEmpty()) {
                    yield new Violacao("LIMITE_CUSTO", "Custo da chamada indisponível para validação segura");
                }
                yield custo.orElseThrow().compareTo(politica.maximoCustoEstimadoUsd()) > 0
                        ? new Violacao("LIMITE_CUSTO", "Limite de custo estimado por chamada excedido") : null;
            }
        };
    }

    private Optional<BigDecimal> custoEstimado(SolicitacaoIa solicitacao) {
        if (solicitacao.ferramentaId() == null || solicitacao.modeloId() == null) return Optional.empty();
        var precos = jdbc.query("""
                SELECT input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens
                FROM ai_models WHERE ai_tool_id = ? AND model_id = ?
                """, (rs, row) -> new Precos(rs.getBigDecimal(1), rs.getBigDecimal(2)),
                solicitacao.ferramentaId(), solicitacao.modeloId()).stream().findFirst();
        if (precos.isEmpty() || precos.orElseThrow().entrada() == null || precos.orElseThrow().saida() == null) {
            return Optional.empty();
        }
        var tokensEntrada = BigDecimal.valueOf((solicitacao.entrada().length() + 3L) / 4L);
        return Optional.of(precos.orElseThrow().entrada().multiply(tokensEntrada).add(
                        precos.orElseThrow().saida().multiply(BigDecimal.valueOf(solicitacao.maximoTokensSaida())))
                .divide(BigDecimal.valueOf(1000), 8, RoundingMode.HALF_UP));
    }

    private static Politica mapear(ResultSet rs, int row) throws SQLException {
        var fim = rs.getTimestamp("effective_until");
        var risco = rs.getString("blocked_risk_category");
        return new Politica(rs.getString("policy_id"), rs.getString("company_id"),
                rs.getString("policy_name"), TipoRegra.valueOf(rs.getString("rule_type")),
                rs.getString("ai_tool_id"), rs.getString("model_id"),
                (Integer) rs.getObject("max_output_tokens"), rs.getBigDecimal("max_estimated_cost_usd"),
                risco == null ? null : CategoriaRiscoPolitica.valueOf(risco),
                rs.getTimestamp("effective_from").toInstant(), fim == null ? null : fim.toInstant(),
                Status.valueOf(rs.getString("policy_status")), rs.getTimestamp("updated_at").toInstant());
    }

    private static void validar(String empresaId, Entrada entrada) {
        validarId(empresaId);
        validarCamposBasicos(entrada);
        validarEscopo(entrada);
        validarRegra(entrada);
    }

    private static void validarCamposBasicos(Entrada entrada) {
        if (entrada == null) throw new PoliticaInvalidaException();
        validarNome(entrada.nome());
        if (entrada.tipoRegra() == null) throw new PoliticaInvalidaException();
        if (entrada.inicioVigencia() == null) throw new PoliticaInvalidaException();
        if (entrada.status() == null) throw new PoliticaInvalidaException();
        if (entrada.fimVigencia() != null && !entrada.fimVigencia().isAfter(entrada.inicioVigencia())) {
            throw new PoliticaInvalidaException();
        }
    }

    private static void validarNome(String nome) {
        if (nome == null || nome.isBlank() || nome.strip().length() > 150) {
            throw new PoliticaInvalidaException();
        }
    }

    private static void validarEscopo(Entrada entrada) {
        var ferramenta = vazioParaNulo(entrada.ferramentaId());
        var modelo = vazioParaNulo(entrada.modeloId());
        if ((ferramenta == null) != (modelo == null)) throw new PoliticaInvalidaException();
        if (ferramenta != null) {
            validarId(ferramenta);
            validarId(modelo);
        }
    }

    private static void validarRegra(Entrada entrada) {
        var correta = switch (entrada.tipoRegra()) {
            case LIMITE_TOKENS_SAIDA -> regraTokensValida(entrada);
            case LIMITE_CUSTO_ESTIMADO_USD -> regraCustoValida(entrada);
            case CATEGORIA_RISCO_BLOQUEADA -> regraRiscoValida(entrada);
        };
        if (!correta) throw new PoliticaInvalidaException();
    }

    private static boolean regraTokensValida(Entrada entrada) {
        return entrada.maximoTokensSaida() != null
                && entrada.maximoTokensSaida() > 0
                && entrada.maximoCustoEstimadoUsd() == null
                && entrada.categoriaRiscoBloqueada() == null;
    }

    private static boolean regraCustoValida(Entrada entrada) {
        return entrada.maximoCustoEstimadoUsd() != null
                && entrada.maximoCustoEstimadoUsd().signum() >= 0
                && entrada.maximoTokensSaida() == null
                && entrada.categoriaRiscoBloqueada() == null;
    }

    private static boolean regraRiscoValida(Entrada entrada) {
        return entrada.categoriaRiscoBloqueada() != null
                && entrada.maximoTokensSaida() == null
                && entrada.maximoCustoEstimadoUsd() == null;
    }

    private static void validarId(String id) {
        if (!FormatoIdentificador.valido(id, 64)) throw new PoliticaInvalidaException();
    }

    private static String vazioParaNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    private static Object[] concatenar(Object[] inicio, Object... fim) {
        var resultado = java.util.Arrays.copyOf(inicio, inicio.length + fim.length);
        System.arraycopy(fim, 0, resultado, inicio.length, fim.length);
        return resultado;
    }

    private record Violacao(String categoria, String regra) { }
    private record Precos(BigDecimal entrada, BigDecimal saida) { }
}
