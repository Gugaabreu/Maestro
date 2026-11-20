CREATE TABLE learning_techniques (
    technique_id UUID PRIMARY KEY,
    code VARCHAR(6) NOT NULL,
    title VARCHAR(200) NOT NULL,
    lesson_type VARCHAR(12) NOT NULL,
    target_roles JSONB NOT NULL,
    target_duration_seconds INTEGER NOT NULL,
    rubric JSONB NOT NULL,
    corpus_version VARCHAR(40) NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT uk_learning_techniques_version UNIQUE (code, corpus_version),
    CONSTRAINT uk_learning_techniques_id_version UNIQUE (technique_id, corpus_version),
    CONSTRAINT ck_learning_techniques_code CHECK (REGEXP_LIKE(code, '^ML-[PIG][0-9]{2}$')),
    CONSTRAINT ck_learning_techniques_type CHECK (lesson_type IN ('PROMPTS', 'INSIGHT', 'GRAFICOS')),
    CONSTRAINT ck_learning_techniques_duration CHECK (target_duration_seconds > 0)
);

CREATE TABLE learning_corpus_entries (
    entry_id UUID PRIMARY KEY,
    technique_id UUID NOT NULL,
    company_id VARCHAR(64) REFERENCES companies (company_id),
    entry_type VARCHAR(30) NOT NULL,
    content TEXT NOT NULL,
    corpus_version VARCHAR(40) NOT NULL,
    CONSTRAINT fk_learning_corpus_version FOREIGN KEY (technique_id, corpus_version)
        REFERENCES learning_techniques (technique_id, corpus_version),
    CONSTRAINT uk_learning_corpus_scope UNIQUE NULLS NOT DISTINCT (technique_id, entry_type, company_id)
);

CREATE TABLE learning_trigger_rules (
    rule_id UUID PRIMARY KEY,
    technique_id UUID NOT NULL REFERENCES learning_techniques (technique_id),
    company_id VARCHAR(64) REFERENCES companies (company_id),
    trigger_type VARCHAR(12) NOT NULL,
    active BOOLEAN NOT NULL,
    conditions JSONB NOT NULL,
    window_days INTEGER,
    precedence INTEGER NOT NULL,
    CONSTRAINT uk_learning_trigger_scope UNIQUE NULLS NOT DISTINCT (technique_id, company_id),
    CONSTRAINT ck_learning_trigger_type CHECK (trigger_type IN ('OCORRENCIA', 'INDICADOR', 'TELA', 'PEDIDO')),
    CONSTRAINT ck_learning_trigger_window CHECK (window_days > 0)
);
