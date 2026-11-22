INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
VALUES ('MAESTRO', 'Maestro Plataforma', 'Tecnologia', 'Plataforma', 0);

INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
VALUES ('MAESTRO-APRENDIZADO', 'MAESTRO', 'Aprendizado', 'aprendizado');

INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
VALUES ('MAESTRO-APRENDIZADO', 'MAESTRO', 'Servico de aprendizado', 'servico de aprendizado');

INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active)
VALUES ('MAESTRO-APRENDIZADO', 'MAESTRO', 'MAESTRO-APRENDIZADO', 'MAESTRO-APRENDIZADO',
        'Tecnico', CURRENT_DATE, FALSE);

-- Identidade interna para a FK de consumo. O hash foi gerado com um valor aleatorio descartado.
INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
VALUES ('MAESTRO-APRENDIZADO', 'MAESTRO', 'aprendizado@maestro.invalid',
        '$2a$10$OfGHeiJMdtqdZLsowANMdO1d1PEwr.nH1.k99XF076rRA49RU/o4q',
        FALSE, 'COLLABORATOR', 'Gerador de licoes Maestro');

-- Os registros espelham as linhas T13 e M20 da carga inicial para funcionar antes ou depois da importacao.
INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
SELECT 'T13', 'OpenAI API', 'OpenAI', 'API de Modelo', 'CONSUMO (PAY-AS-YOU-GO)'
WHERE NOT EXISTS (SELECT 1 FROM ai_tools WHERE ai_tool_id = 'T13');

INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family,
                       input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens)
SELECT 'M20', 'T13', 'gpt-4o-mini', 'GPT', 0.00015, 0.00060
WHERE NOT EXISTS (SELECT 1 FROM ai_models WHERE model_id = 'M20');

INSERT INTO authorized_ai_models (company_id, ai_tool_id, model_id, authorization_status, updated_at)
VALUES ('MAESTRO', 'T13', 'M20', 'AUTORIZADO', CURRENT_TIMESTAMP);
