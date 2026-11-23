-- V49 was applied with two table layouts in local development databases.
-- Keep the remote V49 as the canonical history and normalize both layouts here.
CREATE TABLE IF NOT EXISTS recurrence_threshold_settings (
    company_id VARCHAR(64) PRIMARY KEY,
    minimum_calls INTEGER NOT NULL,
    solution_creation_cost_usd NUMERIC(19, 4),
    expected_reduction_percent NUMERIC(5, 2),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by VARCHAR(64),
    CONSTRAINT fk_recurrence_threshold_company FOREIGN KEY (company_id) REFERENCES companies (company_id),
    CONSTRAINT fk_recurrence_threshold_actor FOREIGN KEY (company_id, updated_by)
        REFERENCES auth_users (company_id, user_id),
    CONSTRAINT ck_recurrence_threshold_minimum CHECK (minimum_calls BETWEEN 1 AND 100000),
    CONSTRAINT ck_recurrence_threshold_cost CHECK (solution_creation_cost_usd IS NULL OR solution_creation_cost_usd >= 0),
    CONSTRAINT ck_recurrence_threshold_reduction CHECK (
        expected_reduction_percent IS NULL OR expected_reduction_percent BETWEEN 0.01 AND 100
    )
);

ALTER TABLE recurrence_threshold_settings
    ALTER COLUMN updated_by DROP NOT NULL,
    ALTER COLUMN solution_creation_cost_usd DROP NOT NULL,
    ALTER COLUMN expected_reduction_percent DROP NOT NULL,
    ALTER COLUMN expected_reduction_percent TYPE NUMERIC(5, 2)
        USING expected_reduction_percent::NUMERIC(5, 2);

DO $$
BEGIN
    IF to_regclass('public.recurrence_agent_settings') IS NOT NULL THEN
        INSERT INTO recurrence_threshold_settings (
            company_id, minimum_calls, solution_creation_cost_usd,
            expected_reduction_percent, updated_at, updated_by
        )
        SELECT company_id, minimum_calls, solution_creation_cost_usd,
               expected_reduction_percent, updated_at, NULL
        FROM recurrence_agent_settings
        ON CONFLICT (company_id) DO UPDATE SET
            minimum_calls = EXCLUDED.minimum_calls,
            solution_creation_cost_usd = EXCLUDED.solution_creation_cost_usd,
            expected_reduction_percent = EXCLUDED.expected_reduction_percent,
            updated_at = EXCLUDED.updated_at,
            updated_by = EXCLUDED.updated_by
        WHERE EXCLUDED.updated_at > recurrence_threshold_settings.updated_at;

        DROP TABLE recurrence_agent_settings;
    END IF;
END $$;

ALTER TABLE recurrence_threshold_settings
    DROP CONSTRAINT IF EXISTS ck_recurrence_threshold_cost,
    ADD CONSTRAINT ck_recurrence_threshold_cost CHECK (
        solution_creation_cost_usd IS NULL OR solution_creation_cost_usd >= 0
    ),
    DROP CONSTRAINT IF EXISTS ck_recurrence_threshold_reduction,
    ADD CONSTRAINT ck_recurrence_threshold_reduction CHECK (
        expected_reduction_percent IS NULL OR
        expected_reduction_percent BETWEEN 0.01 AND 100
    );
