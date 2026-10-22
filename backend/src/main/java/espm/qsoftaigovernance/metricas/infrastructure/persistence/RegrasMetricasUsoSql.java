package espm.qsoftaigovernance.metricas.infrastructure.persistence;

/**
 * Fonte única das classificações SQL usadas pelas métricas de uso.
 *
 * <p>Os fragmentos usam os aliases {@code u} para uso e {@code a} para a
 * aprovação. Centralizá-los impede que o dashboard e o ranking interpretem
 * os mesmos registros de maneiras diferentes.</p>
 */
final class RegrasMetricasUsoSql {
    static final String STATUS_SUCESSO = "LOWER(TRIM(u.request_status)) = 'success'";
    static final String STATUS_PRESENTE = "u.request_status IS NOT NULL AND TRIM(u.request_status) <> ''";
    static final String TOKENS_PRESENTES = "u.input_tokens IS NOT NULL AND u.output_tokens IS NOT NULL";

    static final String REGRA_POLITICA = """
            CASE
                WHEN a.approved_ai_tool_id IS NULL THEN 'APROVACAO_AUSENTE'
                WHEN LOWER(TRIM(a.approval_status)) <> 'aprovado' THEN 'STATUS_NAO_APROVADO'
                WHEN a.approval_date > CAST(u.occurred_at AS DATE) THEN 'APROVACAO_POSTERIOR_AO_USO'
                WHEN NOT EXISTS (
                    SELECT 1 FROM approved_ai_tool_departments ad
                    WHERE ad.approved_ai_tool_id = a.approved_ai_tool_id
                      AND ad.company_id = u.company_id
                      AND ad.department_id = u.department_id
                ) THEN 'DEPARTAMENTO_NAO_PERMITIDO'
                ELSE 'PERMITIDO'
            END
            """;

    static final String DADOS_POLITICA_PRESENTES = """
            CASE WHEN a.approved_ai_tool_id IS NOT NULL
                       AND EXISTS (
                           SELECT 1 FROM approved_ai_tool_departments cobertura
                           WHERE cobertura.approved_ai_tool_id = a.approved_ai_tool_id
                             AND cobertura.company_id = u.company_id
                       )
                 THEN TRUE ELSE FALSE END
            """;

    private RegrasMetricasUsoSql() {
    }
}
