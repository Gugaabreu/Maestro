CREATE TABLE ai_governance_policies (
    policy_id VARCHAR(64) NOT NULL,
    company_id VARCHAR(64) NOT NULL,
    policy_name VARCHAR(150) NOT NULL,
    rule_type VARCHAR(40) NOT NULL,
    ai_tool_id VARCHAR(64),
    model_id VARCHAR(64),
    max_output_tokens INTEGER,
    max_estimated_cost_usd NUMERIC(19, 8),
    blocked_risk_category VARCHAR(16),
    effective_from TIMESTAMP WITH TIME ZONE NOT NULL,
    effective_until TIMESTAMP WITH TIME ZONE,
    policy_status VARCHAR(16) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_ai_governance_policies PRIMARY KEY (policy_id),
    CONSTRAINT uk_ai_governance_policies_tenant_id UNIQUE (company_id, policy_id),
    CONSTRAINT fk_ai_governance_policies_company FOREIGN KEY (company_id)
        REFERENCES companies (company_id),
    CONSTRAINT fk_ai_governance_policies_model FOREIGN KEY (ai_tool_id, model_id)
        REFERENCES ai_models (ai_tool_id, model_id),
    CONSTRAINT ck_ai_governance_policies_rule CHECK (rule_type IN (
        'LIMITE_TOKENS_SAIDA', 'LIMITE_CUSTO_ESTIMADO_USD', 'CATEGORIA_RISCO_BLOQUEADA'
    )),
    CONSTRAINT ck_ai_governance_policies_status CHECK (policy_status IN ('ATIVA', 'INATIVA')),
    CONSTRAINT ck_ai_governance_policies_risk CHECK (
        blocked_risk_category IS NULL OR blocked_risk_category IN ('BAIXO', 'MEDIO', 'ALTO', 'CRITICO')
    ),
    CONSTRAINT ck_ai_governance_policies_period CHECK (
        effective_until IS NULL OR effective_until > effective_from
    ),
    CONSTRAINT ck_ai_governance_policies_scope CHECK (
        (ai_tool_id IS NULL AND model_id IS NULL) OR (ai_tool_id IS NOT NULL AND model_id IS NOT NULL)
    ),
    CONSTRAINT ck_ai_governance_policies_value CHECK (
        (rule_type = 'LIMITE_TOKENS_SAIDA' AND max_output_tokens > 0
            AND max_estimated_cost_usd IS NULL AND blocked_risk_category IS NULL)
        OR (rule_type = 'LIMITE_CUSTO_ESTIMADO_USD' AND max_estimated_cost_usd >= 0
            AND max_output_tokens IS NULL AND blocked_risk_category IS NULL)
        OR (rule_type = 'CATEGORIA_RISCO_BLOQUEADA' AND blocked_risk_category IS NOT NULL
            AND max_output_tokens IS NULL AND max_estimated_cost_usd IS NULL)
    )
);

CREATE INDEX ix_ai_governance_policies_active
    ON ai_governance_policies (company_id, policy_status, effective_from, effective_until);

CREATE TABLE ai_governance_alerts (
    alert_id UUID NOT NULL,
    company_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    policy_id VARCHAR(64),
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    category VARCHAR(40) NOT NULL,
    rule_description VARCHAR(250) NOT NULL,
    ai_tool_id VARCHAR(64),
    model_id VARCHAR(64),
    CONSTRAINT pk_ai_governance_alerts PRIMARY KEY (alert_id),
    CONSTRAINT fk_ai_governance_alerts_user FOREIGN KEY (company_id, user_id)
        REFERENCES auth_users (company_id, user_id),
    CONSTRAINT fk_ai_governance_alerts_policy FOREIGN KEY (company_id, policy_id)
        REFERENCES ai_governance_policies (company_id, policy_id),
    CONSTRAINT ck_ai_governance_alerts_category CHECK (category IN (
        'MODELO_NAO_AUTORIZADO', 'LIMITE_TOKENS', 'LIMITE_CUSTO', 'RISCO_BLOQUEADO'
    ))
);

CREATE INDEX ix_ai_governance_alerts_tenant_time
    ON ai_governance_alerts (company_id, occurred_at DESC);
