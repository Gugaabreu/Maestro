-- Executar na base V17 antes da V18. A migração só deve prosseguir com zero linhas.
SELECT 'USUARIO_FORA_DO_TENANT' AS problema, lote.batch_id, lote.company_id,
       lote.created_by_user_id AS referencia_id, usuario.company_id AS referencia_empresa_id
FROM import_batches lote
JOIN auth_users usuario ON usuario.user_id = lote.created_by_user_id
WHERE usuario.company_id IS DISTINCT FROM lote.company_id
UNION ALL
SELECT 'LOTE_ANTERIOR_FORA_DO_TENANT', lote.batch_id, lote.company_id,
       lote.previous_batch_id, anterior.company_id
FROM import_batches lote
JOIN import_batches anterior ON anterior.batch_id = lote.previous_batch_id
WHERE anterior.company_id IS DISTINCT FROM lote.company_id
UNION ALL
SELECT 'LOTE_DUPLICADO_FORA_DO_TENANT', lote.batch_id, lote.company_id,
       lote.duplicate_of_batch_id, original.company_id
FROM import_batches lote
JOIN import_batches original ON original.batch_id = lote.duplicate_of_batch_id
WHERE original.company_id IS DISTINCT FROM lote.company_id
ORDER BY problema, batch_id;
