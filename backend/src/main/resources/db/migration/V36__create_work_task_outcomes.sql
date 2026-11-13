-- Resultado de tarefas importadas de um sistema de trabalho. A fonte registra
-- esforço humano e aprovação; chamadas de IA são vinculadas separadamente.
CREATE TABLE work_task_outcomes (
    task_id VARCHAR(64) PRIMARY KEY,
    company_id VARCHAR(64) NOT NULL,
    department_id VARCHAR(64) NOT NULL,
    employee_id VARCHAR(64) NOT NULL,
    task_type VARCHAR(100) NOT NULL,
    complexity VARCHAR(20) NOT NULL,
    completed_at TIMESTAMP NOT NULL,
    work_minutes INTEGER NOT NULL,
    approved BOOLEAN NOT NULL,
    revision_count INTEGER NOT NULL,
    source_system VARCHAR(100) NOT NULL,
    source_reference VARCHAR(100) NOT NULL,
    data_origin VARCHAR(30) NOT NULL,
    CONSTRAINT fk_work_task_outcomes_employee FOREIGN KEY (company_id, employee_id)
        REFERENCES employees (company_id, employee_id),
    CONSTRAINT fk_work_task_outcomes_department FOREIGN KEY (company_id, department_id)
        REFERENCES departments (company_id, department_id),
    CONSTRAINT ck_work_task_outcomes_minutes CHECK (work_minutes > 0),
    CONSTRAINT ck_work_task_outcomes_revisions CHECK (revision_count >= 0),
    CONSTRAINT ck_work_task_outcomes_complexity CHECK (complexity IN ('SIMPLES', 'INTERMEDIARIA', 'COMPLEXA')),
    CONSTRAINT ck_work_task_outcomes_origin CHECK (data_origin IN ('INTEGRACAO', 'DEMONSTRACAO_SINTETICA')),
    CONSTRAINT uk_work_task_outcomes_source UNIQUE (company_id, source_system, source_reference)
);

CREATE TABLE work_task_ai_usage (
    task_id VARCHAR(64) NOT NULL REFERENCES work_task_outcomes (task_id),
    usage_id VARCHAR(64) NOT NULL UNIQUE REFERENCES ai_usage_logs (usage_id),
    PRIMARY KEY (task_id, usage_id)
);

CREATE INDEX idx_work_task_outcomes_scope
    ON work_task_outcomes (company_id, department_id, completed_at, task_type, complexity);
