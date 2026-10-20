ALTER TABLE security_events ADD COLUMN department_id VARCHAR(64);

-- Registros anteriores nao possuem o departamento historico. O backfill usa a
-- atribuicao atual; novos eventos persistem o departamento no momento do fato.
UPDATE security_events s
SET department_id = (
    SELECT e.department_id
    FROM employees e
    WHERE e.company_id = s.company_id
      AND e.employee_id = s.employee_id
);

ALTER TABLE security_events ALTER COLUMN department_id SET NOT NULL;

ALTER TABLE security_events
    ADD CONSTRAINT fk_security_events_department
        FOREIGN KEY (company_id, department_id)
        REFERENCES departments (company_id, department_id);

CREATE INDEX idx_security_events_company_department_time
    ON security_events (company_id, department_id, occurred_at);
