ALTER TABLE ai_governance_alerts ADD COLUMN severity VARCHAR(16);
ALTER TABLE ai_governance_alerts ADD COLUMN department_id VARCHAR(64);
ALTER TABLE ai_governance_alerts ADD COLUMN alert_status VARCHAR(16) NOT NULL DEFAULT 'ABERTO';
ALTER TABLE ai_governance_alerts ADD COLUMN acknowledged_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE ai_governance_alerts ADD COLUMN acknowledged_by VARCHAR(64);
ALTER TABLE ai_governance_alerts ADD COLUMN resolved_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE ai_governance_alerts ADD COLUMN resolved_by VARCHAR(64);
ALTER TABLE ai_governance_alerts ADD COLUMN resolution_note VARCHAR(500);

UPDATE ai_governance_alerts
SET severity = CASE category
    WHEN 'LIMITE_TOKENS' THEN 'MEDIA'
    WHEN 'LIMITE_CUSTO' THEN 'ALTA'
    WHEN 'MODELO_NAO_AUTORIZADO' THEN 'ALTA'
    WHEN 'RISCO_BLOQUEADO' THEN 'CRITICA'
END;

UPDATE ai_governance_alerts a
SET department_id = (
    SELECT e.department_id FROM employees e
    WHERE e.company_id = a.company_id AND e.employee_id = a.user_id
);

ALTER TABLE ai_governance_alerts ALTER COLUMN severity SET NOT NULL;
ALTER TABLE ai_governance_alerts ALTER COLUMN department_id SET NOT NULL;
ALTER TABLE ai_governance_alerts ADD CONSTRAINT fk_ai_governance_alerts_department
    FOREIGN KEY (company_id, department_id) REFERENCES departments (company_id, department_id);
ALTER TABLE ai_governance_alerts ADD CONSTRAINT ck_ai_governance_alerts_severity
    CHECK (severity IN ('BAIXA', 'MEDIA', 'ALTA', 'CRITICA'));
ALTER TABLE ai_governance_alerts ADD CONSTRAINT ck_ai_governance_alerts_status
    CHECK (alert_status IN ('ABERTO', 'RECONHECIDO', 'RESOLVIDO'));
ALTER TABLE ai_governance_alerts ADD CONSTRAINT ck_ai_governance_alerts_acknowledgement CHECK (
        (alert_status = 'ABERTO' AND acknowledged_at IS NULL AND acknowledged_by IS NULL
            AND resolved_at IS NULL AND resolved_by IS NULL)
        OR (alert_status = 'RECONHECIDO' AND acknowledged_at IS NOT NULL AND acknowledged_by IS NOT NULL
            AND resolved_at IS NULL AND resolved_by IS NULL)
        OR (alert_status = 'RESOLVIDO' AND resolved_at IS NOT NULL AND resolved_by IS NOT NULL)
    );

CREATE INDEX ix_ai_governance_alerts_filters
    ON ai_governance_alerts (
        company_id, department_id, alert_status, severity, category, occurred_at DESC
    );
