CREATE TABLE demo_tenants (
    company_id VARCHAR(64) PRIMARY KEY,
    marked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_demo_tenant_company FOREIGN KEY (company_id) REFERENCES companies (company_id)
);

CREATE TABLE initial_dataset_loads (
    load_id UUID PRIMARY KEY,
    target_company_id VARCHAR(64) NOT NULL,
    actor_user_id VARCHAR(64) NOT NULL,
    source_directory VARCHAR(255) NOT NULL,
    manifest_sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE,
    failure_file VARCHAR(255),
    failure_message VARCHAR(500),
    CONSTRAINT fk_initial_load_actor FOREIGN KEY (actor_user_id) REFERENCES auth_users (user_id),
    CONSTRAINT ck_initial_load_status CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED')),
    CONSTRAINT ck_initial_load_dates CHECK (
        (status = 'RUNNING' AND finished_at IS NULL)
        OR (status <> 'RUNNING' AND finished_at IS NOT NULL)
    )
);

CREATE TABLE initial_dataset_load_files (
    load_id UUID NOT NULL,
    file_type VARCHAR(40) NOT NULL,
    source_file_name VARCHAR(255) NOT NULL,
    source_sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    rows_read BIGINT NOT NULL,
    rows_valid BIGINT NOT NULL,
    rows_inserted BIGINT NOT NULL,
    rows_updated BIGINT NOT NULL,
    rows_existing BIGINT NOT NULL,
    rows_rejected BIGINT NOT NULL,
    rows_other_tenants BIGINT NOT NULL,
    failure_message VARCHAR(500),
    PRIMARY KEY (load_id, file_type),
    CONSTRAINT fk_initial_load_file_load FOREIGN KEY (load_id)
        REFERENCES initial_dataset_loads (load_id) ON DELETE CASCADE,
    CONSTRAINT ck_initial_load_file_status CHECK (status IN ('SUCCESS', 'DUPLICATE', 'FAILED')),
    CONSTRAINT ck_initial_load_file_counts CHECK (
        rows_read >= 0 AND rows_valid >= 0 AND rows_inserted >= 0 AND rows_updated >= 0
        AND rows_existing >= 0 AND rows_rejected >= 0 AND rows_other_tenants >= 0
        AND rows_read = rows_valid + rows_rejected + rows_other_tenants
        AND (status = 'FAILED' OR rows_valid = rows_inserted + rows_updated + rows_existing)
    )
);

CREATE TABLE initial_dataset_file_idempotency (
    target_company_id VARCHAR(64) NOT NULL,
    file_type VARCHAR(40) NOT NULL,
    source_sha256 VARCHAR(64) NOT NULL,
    canonical_load_id UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (target_company_id, file_type, source_sha256),
    CONSTRAINT fk_initial_file_idempotency_load FOREIGN KEY (canonical_load_id)
        REFERENCES initial_dataset_loads (load_id)
);

CREATE INDEX idx_initial_load_company_started
    ON initial_dataset_loads (target_company_id, started_at DESC);
