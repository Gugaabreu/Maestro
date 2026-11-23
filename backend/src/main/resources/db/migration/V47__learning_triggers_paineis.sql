-- Ativa os gatilhos do painel de gestor e do administrador da empresa.
-- As técnicas e suas versões ativas já pertencem ao catálogo publicado.
INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
SELECT CAST('1f76a3de-3020-417e-bb35-6c3b908e8770' AS UUID),
       tecnica.technique_id, 'TELA', TRUE, CAST('[]' AS JSONB), 1
FROM learning_techniques tecnica
WHERE tecnica.code = 'ML-G01' AND tecnica.active = TRUE
  AND NOT EXISTS (SELECT 1 FROM learning_trigger_rules regra
                  WHERE regra.technique_id = tecnica.technique_id AND regra.company_id IS NULL);

INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
SELECT CAST('0f5ae3e0-6f3b-4494-9acd-b9af8e7772a1' AS UUID),
       tecnica.technique_id, 'OCORRENCIA', TRUE, CAST('[]' AS JSONB), 1
FROM learning_techniques tecnica
WHERE tecnica.code = 'ML-I02' AND tecnica.active = TRUE
  AND NOT EXISTS (SELECT 1 FROM learning_trigger_rules regra
                  WHERE regra.technique_id = tecnica.technique_id AND regra.company_id IS NULL);
