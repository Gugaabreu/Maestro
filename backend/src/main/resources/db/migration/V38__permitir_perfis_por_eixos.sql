-- Abre a tabela de perfis para a geração por eixos (sui376-eixos-2.0.0) sem
-- tocar nas atribuições já publicadas pelo k-means (sui376-kmeans-1.0.0).
--
-- A V34 criou as três CHECK sem nome, e apagar restrição anônima não é portável
-- entre PostgreSQL e H2. Por isso a tabela é recriada com as mesmas colunas, as
-- mesmas regras e agora com nomes explícitos, ganhando active_days_3m e as
-- siglas da nova geração. Nenhuma linha existente é descartada: o conteúdo é
-- copiado antes da troca, e active_days_3m nasce nulo para a geração antiga.
-- Nenhuma chave estrangeira aponta para esta tabela, então a recriação é segura.

CREATE TABLE ai_usage_profile_snapshots_nova (
    company_id VARCHAR(64) NOT NULL,
    employee_id VARCHAR(64) NOT NULL,
    department_id VARCHAR(64) NOT NULL,
    period DATE NOT NULL,
    model_version VARCHAR(64) NOT NULL,
    profile_status VARCHAR(32) NOT NULL,
    usage_evidence_band VARCHAR(32) NOT NULL,
    profile_id VARCHAR(3),
    tokens_per_request_3m NUMERIC,
    distinct_tools_3m INTEGER,
    success_rate_3m NUMERIC,
    active_days_3m NUMERIC,
    CONSTRAINT pk_ai_usage_profile_snapshots
        PRIMARY KEY (company_id, employee_id, period, model_version),
    CONSTRAINT fk_ai_usage_profiles_tenant
        FOREIGN KEY (company_id) REFERENCES demo_tenants (company_id),
    CONSTRAINT fk_ai_usage_profiles_employee
        FOREIGN KEY (company_id, employee_id) REFERENCES employees (company_id, employee_id),
    CONSTRAINT fk_ai_usage_profiles_department
        FOREIGN KEY (company_id, department_id) REFERENCES departments (company_id, department_id),
    CONSTRAINT ck_ai_usage_profiles_demo_period
        CHECK (company_id = 'C01' AND EXTRACT(DAY FROM period) = 1),
    CONSTRAINT ck_ai_usage_profiles_evidence_band
        CHECK (usage_evidence_band IN ('NO_REQUESTS', 'ONE_REQUEST',
                                       'LOW_VOLUME_2_TO_4_REQUESTS', 'FIVE_OR_MORE_REQUESTS')),
    -- Cada linha pertence a exatamente uma geração: ou às features do k-means,
    -- ou às do modelo por eixos, ou a nenhuma delas quando não há perfil.
    CONSTRAINT ck_ai_usage_profiles_features CHECK (
        (profile_status = 'ELIGIBLE' AND profile_id IN ('P01', 'P02')
         AND tokens_per_request_3m IS NOT NULL AND tokens_per_request_3m >= 0
         AND distinct_tools_3m IS NOT NULL AND distinct_tools_3m >= 0
         AND success_rate_3m IS NOT NULL AND success_rate_3m BETWEEN 0 AND 1
         AND active_days_3m IS NULL)
        OR
        (profile_status = 'ELIGIBLE' AND profile_id IN ('ER', 'EL', 'BR', 'BL')
         AND tokens_per_request_3m IS NOT NULL AND tokens_per_request_3m >= 0
         AND active_days_3m IS NOT NULL AND active_days_3m >= 0
         AND distinct_tools_3m IS NULL AND success_rate_3m IS NULL)
        OR
        (profile_status IN ('NO_OBSERVED_USAGE', 'INSUFFICIENT_HISTORY', 'EMPLOYMENT_STATUS_UNDATED')
         AND profile_id IS NULL AND tokens_per_request_3m IS NULL AND distinct_tools_3m IS NULL
         AND success_rate_3m IS NULL AND active_days_3m IS NULL)
    )
);

INSERT INTO ai_usage_profile_snapshots_nova (
    company_id, employee_id, department_id, period, model_version, profile_status,
    usage_evidence_band, profile_id, tokens_per_request_3m, distinct_tools_3m,
    success_rate_3m, active_days_3m
)
SELECT company_id, employee_id, department_id, period, model_version, profile_status,
       usage_evidence_band, profile_id, tokens_per_request_3m, distinct_tools_3m,
       success_rate_3m, NULL
FROM ai_usage_profile_snapshots;

DROP TABLE ai_usage_profile_snapshots;

ALTER TABLE ai_usage_profile_snapshots_nova RENAME TO ai_usage_profile_snapshots;

CREATE INDEX idx_ai_usage_profiles_period
    ON ai_usage_profile_snapshots (company_id, period, model_version, department_id);
