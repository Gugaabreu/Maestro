ALTER TABLE security_events ADD COLUMN department_id VARCHAR(64);

-- O departamento historico nao pode ser inferido com seguranca para registros
-- anteriores. Esses registros permanecem sem departamento e, portanto, nao
-- participam de agregacoes departamentais. Novos eventos devem persistir o
-- snapshot do departamento no momento do fato.

ALTER TABLE security_events
    ADD CONSTRAINT fk_security_events_department
        FOREIGN KEY (company_id, department_id)
        REFERENCES departments (company_id, department_id);

CREATE INDEX idx_security_events_company_department_time
    ON security_events (company_id, department_id, occurred_at);
