CREATE TABLE ai_usage_profile_snapshots (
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
    PRIMARY KEY (company_id, employee_id, period, model_version),
    FOREIGN KEY (company_id) REFERENCES demo_tenants (company_id),
    FOREIGN KEY (company_id, employee_id) REFERENCES employees (company_id, employee_id),
    FOREIGN KEY (company_id, department_id) REFERENCES departments (company_id, department_id),
    CHECK (company_id = 'C01' AND EXTRACT(DAY FROM period) = 1),
    CHECK (usage_evidence_band IN ('NO_REQUESTS', 'ONE_REQUEST',
                                  'LOW_VOLUME_2_TO_4_REQUESTS', 'FIVE_OR_MORE_REQUESTS')),
    CHECK (
        (profile_status = 'ELIGIBLE' AND profile_id IS NOT NULL AND profile_id IN ('P01', 'P02')
         AND tokens_per_request_3m IS NOT NULL AND tokens_per_request_3m >= 0
         AND distinct_tools_3m IS NOT NULL AND distinct_tools_3m >= 0
         AND success_rate_3m IS NOT NULL AND success_rate_3m BETWEEN 0 AND 1)
        OR
        (profile_status IN ('NO_OBSERVED_USAGE', 'INSUFFICIENT_HISTORY', 'EMPLOYMENT_STATUS_UNDATED')
         AND profile_id IS NULL AND tokens_per_request_3m IS NULL AND distinct_tools_3m IS NULL
         AND success_rate_3m IS NULL)
    )
);

CREATE INDEX idx_ai_usage_profiles_period
    ON ai_usage_profile_snapshots (company_id, period, model_version, department_id);
