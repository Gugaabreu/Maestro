\set ON_ERROR_STOP on
\encoding UTF8

-- Uso exclusivo da homologação isolada da SUI-392, depois de aplicar as migrations.
-- A conta usa o hash do bootstrap exclusivo desta execução. O arquivo não contém senha.
-- A empresa, a lição e a ocorrência abaixo formam uma fixture sintética de teste.

BEGIN;

DO $$
BEGIN
    IF current_database() NOT IN ('sui392_app', 'sui392_app_final') THEN
        RAISE EXCEPTION 'A fixture SUI-392 exige um banco isolado de homologacao.';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM auth_users WHERE email_normalized = 'sui392.bootstrap@example.invalid'
        AND access_role = 'PLATFORM_ADMIN' AND active
    ) THEN
        RAISE EXCEPTION 'Provisione a conta de bootstrap exclusiva da SUI-392 antes da carga.';
    END IF;
END
$$;

INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
VALUES ('C01', 'Empresa Sintética SUI-392', 'Tecnologia', 'Pequena', 1);

INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
VALUES ('SUI392-DEP', 'C01', 'Operações', 'operações');

INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
VALUES ('SUI392-CARGO', 'C01', 'Analista', 'analista');

INSERT INTO employees (
    employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active
)
VALUES ('SUI392-COLABORADOR', 'C01', 'SUI392-DEP', 'SUI392-CARGO', 'Pleno', DATE '2025-01-01', 'TESTE', TRUE);

INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
SELECT 'SUI392-COLABORADOR', 'C01', 'c01.colaborador.sui392@example.invalid', password_hash,
       TRUE, 'COLLABORATOR', 'Colaborador Sintético SUI-392'
FROM auth_users
WHERE email_normalized = 'sui392.bootstrap@example.invalid' AND access_role = 'PLATFORM_ADMIN' AND active;

-- O roteiro usa a variante sintética de ML-P01, com UUID e rubrica fixos.
UPDATE learning_techniques
SET active = FALSE
WHERE code = 'ML-P01' AND active;

INSERT INTO learning_techniques (
    technique_id, code, title, lesson_type, target_roles, target_duration_seconds,
    rubric, corpus_version, active
)
VALUES (
    '00000392-0000-4000-8000-000000000001', 'ML-P01', 'Pratique com dados fictícios', 'PROMPTS',
    '["COLLABORATOR"]'::JSONB, 90, $rubrica$
    {
      "marcadoresObrigatorios": ["[EXEMPLO_FICTICIO]"],
      "termosChave": ["classificar"],
      "criterios": [
        {
          "codigo": "MARCADOR",
          "obrigatorio": true,
          "verificacao": {"tipo": "PRESENCA_DE_MARCADOR", "marcadores": ["[EXEMPLO_FICTICIO]"]},
          "feedback": "Inclua o marcador de exemplo."
        },
        {
          "codigo": "OBJETIVO",
          "obrigatorio": true,
          "verificacao": {"tipo": "PRESENCA_DE_TERMOS", "termos": ["classificar"], "minimo": 1},
          "feedback": "Indique a ação de classificar."
        }
      ]
    }
    $rubrica$::JSONB, 'fixture-sui392-1', TRUE
);

INSERT INTO learning_lessons (
    lesson_id, technique_id, role, theory, concept, practice, challenge_statement, corpus_version, origin
)
VALUES (
    '00000392-0000-4000-8000-000000000002', '00000392-0000-4000-8000-000000000001', 'COLLABORATOR',
    'Use exemplos fictícios ao praticar classificação de itens.',
    'Um marcador ocupa o lugar de um dado real no exemplo.',
    'Troque o nome de um item por [EXEMPLO_FICTICIO] e peça para classificar o item.',
    'Peça para classificar [EXEMPLO_FICTICIO] em uma tabela.', 'fixture-sui392-1', 'CURADA'
);

INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
VALUES (
    '00000392-0000-4000-8000-000000000003', '00000392-0000-4000-8000-000000000001',
    'OCORRENCIA', TRUE, '[]'::JSONB, 1
);

INSERT INTO ai_governance_alerts (alert_id, company_id, department_id, user_id, occurred_at, category, severity, rule_description)
VALUES (
    '00000392-0000-4000-8000-000000000004', 'C01', 'SUI392-DEP', 'SUI392-COLABORADOR',
    CURRENT_TIMESTAMP, 'RISCO_BLOQUEADO', 'CRITICA', 'Ocorrência sintética da homologação SUI-392'
);

COMMIT;
