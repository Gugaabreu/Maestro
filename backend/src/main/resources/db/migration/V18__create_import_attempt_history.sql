ALTER TABLE import_batch_rows ADD COLUMN record_key TEXT;

-- Antes da V18, apenas AI_USAGE_LOGS persistia uma identidade de linha estruturada.
UPDATE import_batch_rows SET record_key = usage_id WHERE usage_id IS NOT NULL;

-- A chave composta impede que o histórico associe um lote a outro tenant.
ALTER TABLE import_batches
    ADD CONSTRAINT uk_import_batches_company_batch UNIQUE (company_id, batch_id);

CREATE TABLE import_attempt_history (
    attempt_id VARCHAR(36) PRIMARY KEY,
    company_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    batch_id VARCHAR(36),
    source_file_name VARCHAR(255) NOT NULL,
    file_name_verified BOOLEAN NOT NULL DEFAULT FALSE,
    source_sha256 VARCHAR(64),
    file_type VARCHAR(40),
    schema_version VARCHAR(16),
    processing_version INTEGER,
    status VARCHAR(24) NOT NULL,
    failure_code VARCHAR(64),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_activity_at TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE,
    total_rows INTEGER NOT NULL DEFAULT 0,
    accepted_rows INTEGER NOT NULL DEFAULT 0,
    rejected_rows INTEGER NOT NULL DEFAULT 0,
    corrected_rows INTEGER NOT NULL DEFAULT 0,
    pending_rows INTEGER NOT NULL DEFAULT 0,
    cancelled_rows INTEGER NOT NULL DEFAULT 0,
    correction_count_complete BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_import_attempt_company FOREIGN KEY (company_id) REFERENCES companies (company_id),
    CONSTRAINT fk_import_attempt_user FOREIGN KEY (company_id, user_id)
        REFERENCES auth_users (company_id, user_id),
    CONSTRAINT fk_import_attempt_batch FOREIGN KEY (company_id, batch_id)
        REFERENCES import_batches (company_id, batch_id),
    CONSTRAINT ck_import_attempt_status CHECK (
        status IN ('EM_PROCESSAMENTO', 'PRONTO', 'COM_ERROS', 'CONFIRMADO', 'CANCELADO', 'DUPLICADO', 'FALHOU')
    ),
    CONSTRAINT ck_import_attempt_counts CHECK (
        total_rows >= 0 AND accepted_rows >= 0 AND rejected_rows >= 0
        AND corrected_rows >= 0 AND pending_rows >= 0 AND cancelled_rows >= 0
        AND total_rows = accepted_rows + rejected_rows + corrected_rows + pending_rows + cancelled_rows
    ),
    CONSTRAINT ck_import_attempt_dates CHECK (
        (status = 'EM_PROCESSAMENTO' AND finished_at IS NULL)
        OR (status <> 'EM_PROCESSAMENTO' AND finished_at IS NOT NULL)
    )
);

CREATE INDEX idx_import_attempt_company_started
    ON import_attempt_history (company_id, started_at DESC, attempt_id);

CREATE INDEX idx_import_attempt_batch ON import_attempt_history (batch_id);

-- Lotes de versões anteriores já representam tentativas concluídas; preservar a consulta após o upgrade.
INSERT INTO import_attempt_history (
    attempt_id, company_id, user_id, batch_id, source_file_name, file_name_verified, source_sha256,
    file_type, schema_version, processing_version, status, started_at, last_activity_at, finished_at,
    total_rows, accepted_rows, rejected_rows, corrected_rows, pending_rows, cancelled_rows,
    correction_count_complete
)
SELECT lote.batch_id, lote.company_id, lote.created_by_user_id, lote.batch_id,
       lote.source_file_name, TRUE, lote.source_sha256, lote.file_type, lote.schema_version,
       lote.processing_version, lote.status, lote.created_at, lote.created_at,
       COALESCE(lote.confirmed_at, lote.cancelled_at, lote.created_at),
       lote.total_rows,
       CASE WHEN lote.status = 'CONFIRMADO' THEN lote.valid_rows - COALESCE(corrigidas.quantidade, 0)
            ELSE 0 END,
       lote.invalid_rows,
       CASE WHEN lote.status = 'CONFIRMADO' THEN COALESCE(corrigidas.quantidade, 0) ELSE 0 END,
       CASE WHEN lote.status IN ('PRONTO', 'COM_ERROS') THEN lote.valid_rows ELSE 0 END,
       CASE WHEN lote.status = 'CANCELADO' THEN lote.valid_rows ELSE 0 END,
       NOT EXISTS (
           SELECT 1 FROM import_batch_rows anterior_sem_chave
           WHERE anterior_sem_chave.batch_id = lote.previous_batch_id
             AND anterior_sem_chave.valid = FALSE AND anterior_sem_chave.record_key IS NULL
       )
FROM import_batches lote
LEFT JOIN (
    SELECT atual.batch_id, COUNT(*) AS quantidade
    FROM import_batch_rows atual
    JOIN import_batches origem ON origem.batch_id = atual.batch_id
    WHERE atual.valid = TRUE AND atual.record_key IS NOT NULL
      AND EXISTS (
          SELECT 1 FROM import_batch_rows anterior
          WHERE anterior.batch_id = origem.previous_batch_id
            AND anterior.record_key = atual.record_key AND anterior.valid = FALSE
      )
    GROUP BY atual.batch_id
) corrigidas ON corrigidas.batch_id = lote.batch_id;
