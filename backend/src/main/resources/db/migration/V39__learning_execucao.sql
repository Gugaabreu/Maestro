CREATE TABLE learning_lessons (
    lesson_id UUID PRIMARY KEY,
    technique_id UUID NOT NULL,
    role VARCHAR(16) NOT NULL,
    theory TEXT NOT NULL,
    concept TEXT NOT NULL,
    practice TEXT NOT NULL,
    challenge_statement TEXT NOT NULL,
    corpus_version VARCHAR(40) NOT NULL,
    origin VARCHAR(8) NOT NULL,
    model VARCHAR(200),
    trace_id VARCHAR(128),
    generated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_learning_lessons_version FOREIGN KEY (technique_id, corpus_version)
        REFERENCES learning_techniques (technique_id, corpus_version),
    CONSTRAINT uk_learning_lessons_variant UNIQUE (technique_id, role, origin, corpus_version),
    CONSTRAINT ck_learning_lessons_role CHECK (role IN ('COLLABORATOR', 'MANAGER', 'TENANT_ADMIN')),
    CONSTRAINT ck_learning_lessons_provenance CHECK (
        (origin = 'CURADA' AND model IS NULL AND trace_id IS NULL AND generated_at IS NULL)
        OR (origin = 'GERADA' AND model IS NOT NULL AND LENGTH(TRIM(model)) > 0
            AND trace_id IS NOT NULL AND LENGTH(TRIM(trace_id)) > 0 AND generated_at IS NOT NULL)
    )
);

CREATE TABLE learning_offers (
    offer_id UUID PRIMARY KEY,
    company_id VARCHAR(64) NOT NULL,
    employee_id VARCHAR(64) NOT NULL,
    lesson_id UUID NOT NULL REFERENCES learning_lessons (lesson_id),
    rule_id UUID REFERENCES learning_trigger_rules (rule_id),
    offered_at TIMESTAMP WITH TIME ZONE NOT NULL,
    state VARCHAR(12) NOT NULL,
    period VARCHAR(7) NOT NULL,
    indicator_snapshot JSONB,
    CONSTRAINT fk_learning_offers_employee FOREIGN KEY (company_id, employee_id)
        REFERENCES employees (company_id, employee_id),
    CONSTRAINT ck_learning_offers_state CHECK (state IN ('OFERECIDA', 'INICIADA', 'CONCLUIDA', 'DISPENSADA', 'EXPIRADA')),
    CONSTRAINT ck_learning_offers_period CHECK (REGEXP_LIKE(period, '^[0-9]{4}-(0[1-9]|1[0-2])$'))
);

CREATE INDEX idx_learning_offers_history
    ON learning_offers (company_id, employee_id, lesson_id, offered_at);

CREATE INDEX idx_learning_offers_period
    ON learning_offers (company_id, employee_id, period);

CREATE TABLE learning_progress (
    offer_id UUID NOT NULL REFERENCES learning_offers (offer_id),
    step VARCHAR(10) NOT NULL,
    seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (offer_id, step),
    CONSTRAINT ck_learning_progress_step CHECK (step IN ('TEORIA', 'CONCEITO', 'PRATICA', 'DESAFIO'))
);

CREATE TABLE learning_challenge_results (
    offer_id UUID NOT NULL REFERENCES learning_offers (offer_id),
    attempt INTEGER NOT NULL,
    result VARCHAR(12) NOT NULL,
    criteria_met JSONB NOT NULL,
    criteria_unmet JSONB NOT NULL,
    evaluated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    PRIMARY KEY (offer_id, attempt),
    CONSTRAINT ck_learning_challenges_attempt CHECK (attempt BETWEEN 1 AND 3),
    CONSTRAINT ck_learning_challenges_result CHECK (result IN ('APROVADO', 'NAO_APROVADO')),
    CONSTRAINT uk_learning_challenges_idempotency UNIQUE (offer_id, idempotency_key)
);

CREATE TABLE learning_feedback (
    offer_id UUID PRIMARY KEY REFERENCES learning_offers (offer_id),
    usefulness_score INTEGER NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_learning_feedback_score CHECK (usefulness_score BETWEEN 1 AND 5)
);
