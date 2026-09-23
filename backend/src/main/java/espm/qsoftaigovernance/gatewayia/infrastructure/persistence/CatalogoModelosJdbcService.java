package espm.qsoftaigovernance.gatewayia.infrastructure.persistence;

import espm.qsoftaigovernance.gatewayia.application.CatalogoInvalidoException;
import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoDuplicadoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

@Service
public class CatalogoModelosJdbcService implements CatalogoModelosUseCase {

    private static final String SELECT_BASE = """
            SELECT a.company_id, t.ai_tool_id, t.tool_name, t.provider,
                   m.model_id, m.model_name, m.model_family, a.authorization_status,
                   m.input_price_usd_per_1k_tokens, m.output_price_usd_per_1k_tokens, a.updated_at
            FROM authorized_ai_models a
            JOIN ai_tools t ON t.ai_tool_id = a.ai_tool_id
            JOIN ai_models m ON m.ai_tool_id = a.ai_tool_id AND m.model_id = a.model_id
            """;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CatalogoModelosJdbcService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ModeloAutorizado cadastrar(String empresaId, String ferramentaId, String modeloId, Status status) {
        validar(empresaId, ferramentaId, modeloId, status);
        if (!modeloExiste(ferramentaId, modeloId) || !empresaExiste(empresaId)) {
            throw new ModeloCatalogoNaoEncontradoException();
        }
        try {
            jdbc.update("""
                    INSERT INTO authorized_ai_models
                        (company_id, ai_tool_id, model_id, authorization_status, updated_at)
                    VALUES (?, ?, ?, ?, ?)
                    """, empresaId, ferramentaId, modeloId, status.name(), Timestamp.from(clock.instant()));
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new ModeloCatalogoDuplicadoException();
        } catch (DataIntegrityViolationException exception) {
            throw new ModeloCatalogoNaoEncontradoException();
        }
        return consultar(empresaId, ferramentaId, modeloId).orElseThrow();
    }

    @Override
    @Transactional
    public ModeloAutorizado atualizar(String empresaId, String ferramentaId, String modeloId, Status status) {
        validar(empresaId, ferramentaId, modeloId, status);
        var alterados = jdbc.update("""
                UPDATE authorized_ai_models SET authorization_status = ?, updated_at = ?
                WHERE company_id = ? AND ai_tool_id = ? AND model_id = ?
                """, status.name(), Timestamp.from(clock.instant()), empresaId, ferramentaId, modeloId);
        if (alterados == 0) {
            throw new ModeloCatalogoNaoEncontradoException();
        }
        return consultar(empresaId, ferramentaId, modeloId).orElseThrow();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModeloAutorizado> listar(String empresaId) {
        validarId(empresaId);
        return jdbc.query(SELECT_BASE + """
                WHERE a.company_id = ?
                ORDER BY t.provider, t.tool_name, m.model_name
                """, CatalogoModelosJdbcService::mapear, empresaId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModeloAutorizado> consultar(String empresaId, String ferramentaId, String modeloId) {
        validar(empresaId, ferramentaId, modeloId, Status.AUTORIZADO);
        return jdbc.query(SELECT_BASE + """
                WHERE a.company_id = ? AND a.ai_tool_id = ? AND a.model_id = ?
                """, CatalogoModelosJdbcService::mapear, empresaId, ferramentaId, modeloId)
                .stream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public void exigirAutorizado(
            String empresaId, String ferramentaId, String modeloId, String provedor, String modelo) {
        validarId(empresaId);
        validarId(ferramentaId);
        validarId(modeloId);
        if (provedor == null || provedor.isBlank() || modelo == null || modelo.isBlank()) {
            throw new CatalogoInvalidoException();
        }
        var status = jdbc.query("""
                SELECT a.authorization_status
                FROM authorized_ai_models a
                JOIN ai_tools t ON t.ai_tool_id = a.ai_tool_id
                JOIN ai_models m ON m.ai_tool_id = a.ai_tool_id AND m.model_id = a.model_id
                WHERE a.company_id = ? AND a.ai_tool_id = ? AND a.model_id = ?
                  AND LOWER(t.provider) = LOWER(?) AND m.model_name = ?
                """, (rs, row) -> Status.valueOf(rs.getString(1)),
                empresaId, ferramentaId, modeloId, provedor, modelo)
                .stream().findFirst().orElseThrow(ModeloCatalogoNaoEncontradoException::new);
        if (status != Status.AUTORIZADO) {
            throw new ModeloNaoAutorizadoException();
        }
    }

    private boolean empresaExiste(String empresaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT COUNT(*) > 0 FROM companies WHERE company_id = ?", Boolean.class, empresaId));
    }

    private boolean modeloExiste(String ferramentaId, String modeloId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT COUNT(*) > 0 FROM ai_models WHERE ai_tool_id = ? AND model_id = ?
                """, Boolean.class, ferramentaId, modeloId));
    }

    private static ModeloAutorizado mapear(ResultSet rs, int row) throws SQLException {
        var entrada = rs.getBigDecimal("input_price_usd_per_1k_tokens");
        var saida = rs.getBigDecimal("output_price_usd_per_1k_tokens");
        return new ModeloAutorizado(
                rs.getString("company_id"), rs.getString("ai_tool_id"), rs.getString("tool_name"),
                rs.getString("provider"), rs.getString("model_id"), rs.getString("model_name"),
                rs.getString("model_family"), Status.valueOf(rs.getString("authorization_status")),
                entrada, saida, "USD_POR_MIL_TOKENS", entrada != null, saida != null,
                entrada != null && saida != null,
                rs.getTimestamp("updated_at").toInstant()
        );
    }

    private static void validar(String empresaId, String ferramentaId, String modeloId, Status status) {
        validarId(empresaId);
        validarId(ferramentaId);
        validarId(modeloId);
        if (status == null) throw new CatalogoInvalidoException();
    }

    private static void validarId(String id) {
        if (!FormatoIdentificador.valido(id, 64)) throw new CatalogoInvalidoException();
    }
}
