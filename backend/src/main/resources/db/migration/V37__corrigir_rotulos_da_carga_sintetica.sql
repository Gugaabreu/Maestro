-- Corrige somente textos de apresentação de empresas marcadas como demonstração.
-- IDs, chaves estrangeiras e códigos de domínio permanecem intactos.
UPDATE companies c
SET company_name = m.novo
FROM (VALUES
    ('NexoCode Solucoes', 'NexoCode Soluções'),
    ('Vortice Software', 'Vórtice Software'),
    ('Fincredi Solucoes Financeiras', 'Fincredi Soluções Financeiras'),
    ('Metalurgica Vale Forte', 'Metalúrgica Vale Forte'),
    ('Quimica Bandeirantes', 'Química Bandeirantes'),
    ('TextilNorte Manufatura', 'TêxtilNorte Manufatura')
) AS m(antigo, novo)
WHERE c.company_name = m.antigo
  AND EXISTS (SELECT 1 FROM demo_tenants d WHERE d.company_id = c.company_id);

UPDATE companies c
SET industry = m.novo
FROM (VALUES ('Industria', 'Indústria'), ('Servicos', 'Serviços')) AS m(antigo, novo)
WHERE c.industry = m.antigo
  AND EXISTS (SELECT 1 FROM demo_tenants d WHERE d.company_id = c.company_id);

UPDATE companies c
SET company_size = 'Média'
WHERE c.company_size = 'Media'
  AND EXISTS (SELECT 1 FROM demo_tenants d WHERE d.company_id = c.company_id);

UPDATE departments d
SET department_name = m.novo,
    department_name_normalized = LOWER(m.novo ${name_casefold_collation})
FROM (VALUES
    ('JURIDICO', 'JURÍDICO'),
    ('OPERACOES BANCARIAS', 'OPERAÇÕES BANCÁRIAS'),
    ('TECNOLOGIA DA INFORMACAO', 'TECNOLOGIA DA INFORMAÇÃO'),
    ('PRODUCAO', 'PRODUÇÃO'),
    ('MANUTENCAO', 'MANUTENÇÃO'),
    ('LOGISTICA', 'LOGÍSTICA'),
    ('OPERACOES', 'OPERAÇÕES'),
    ('CRIACAO', 'CRIAÇÃO'),
    ('MIDIA E PERFORMANCE', 'MÍDIA E PERFORMANCE'),
    ('PLANEJAMENTO E ESTRATEGIA', 'PLANEJAMENTO E ESTRATÉGIA'),
    ('OPERACOES DE LOJA', 'OPERAÇÕES DE LOJA'),
    ('LOGISTICA E SUPPLY CHAIN', 'LOGÍSTICA E SUPPLY CHAIN')
) AS m(antigo, novo)
WHERE d.department_name = m.antigo
  AND EXISTS (SELECT 1 FROM demo_tenants t WHERE t.company_id = d.company_id)
  AND NOT EXISTS (
      SELECT 1 FROM departments other
      WHERE other.company_id = d.company_id
        AND other.department_id <> d.department_id
        AND other.department_name_normalized = LOWER(m.novo ${name_casefold_collation})
  );

UPDATE job_roles j
SET job_role_name = m.novo,
    job_role_name_normalized = LOWER(m.novo ${name_casefold_collation})
FROM (VALUES
    ('Analista Juridico', 'Analista Jurídico'),
    ('Analista de Logistica', 'Analista de Logística'),
    ('Analista de Midia Paga', 'Analista de Mídia Paga'),
    ('Analista de Operacoes', 'Analista de Operações'),
    ('Comprador(a) Tecnico(a)', 'Comprador(a) Técnico(a)'),
    ('Controller Junior', 'Controller Júnior'),
    ('Coordenador(a) de Logistica', 'Coordenador(a) de Logística'),
    ('Coordenador(a) de Operacoes', 'Coordenador(a) de Operações'),
    ('Designer Grafico', 'Designer Gráfico'),
    ('Engenheiro(a) de Manutencao', 'Engenheiro(a) de Manutenção'),
    ('Especialista em Midias Digitais', 'Especialista em Mídias Digitais'),
    ('Especialista em Produtos Bancarios', 'Especialista em Produtos Bancários'),
    ('Operador(a) de Producao', 'Operador(a) de Produção'),
    ('Planejador(a) Estrategico(a)', 'Planejador(a) Estratégico(a)'),
    ('Redator(a) Publicitario(a)', 'Redator(a) Publicitário(a)'),
    ('Supervisor(a) de Producao', 'Supervisor(a) de Produção'),
    ('Suporte Tecnico', 'Suporte Técnico'),
    ('Tecnico(a) de Manutencao', 'Técnico(a) de Manutenção'),
    ('Tecnico(a) de Producao', 'Técnico(a) de Produção')
) AS m(antigo, novo)
WHERE j.job_role_name = m.antigo
  AND EXISTS (SELECT 1 FROM demo_tenants t WHERE t.company_id = j.company_id)
  AND NOT EXISTS (
      SELECT 1 FROM job_roles other
      WHERE other.company_id = j.company_id
        AND other.job_role_id <> j.job_role_id
        AND other.job_role_name_normalized = LOWER(m.novo ${name_casefold_collation})
  );

UPDATE employees e
SET seniority = CASE e.seniority WHEN 'Junior' THEN 'Júnior' ELSE 'Sênior' END
WHERE e.seniority IN ('Junior', 'Senior')
  AND EXISTS (SELECT 1 FROM demo_tenants t WHERE t.company_id = e.company_id);
