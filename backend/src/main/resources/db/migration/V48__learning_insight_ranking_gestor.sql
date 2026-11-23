-- Ativa o insight de decisão do gestor quando o ranking autorizado possui ao menos um elegível.
-- A avaliação do sinal permanece no backend; esta migration só publica a regra do catálogo curado.
INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
SELECT CAST('2958472b-6218-48e4-a7a8-1d512672e8f2' AS UUID),
       tecnica.technique_id, 'TELA', TRUE, CAST('[]' AS JSONB), 1
FROM learning_techniques tecnica
WHERE tecnica.code = 'ML-I01' AND tecnica.active = TRUE
  AND NOT EXISTS (SELECT 1 FROM learning_trigger_rules regra
                  WHERE regra.technique_id = tecnica.technique_id AND regra.company_id IS NULL);
