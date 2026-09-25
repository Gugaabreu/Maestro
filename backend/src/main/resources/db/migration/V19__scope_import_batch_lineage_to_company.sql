-- A V16 referencia apenas batch_id; impedir que versões e duplicatas cruzem tenants.
-- A V18 já disponibiliza a chave candidata (company_id, batch_id).
ALTER TABLE import_batches DROP CONSTRAINT fk_import_batches_previous;
ALTER TABLE import_batches
    ADD CONSTRAINT fk_import_batches_previous
        FOREIGN KEY (company_id, previous_batch_id)
        REFERENCES import_batches (company_id, batch_id) ON DELETE CASCADE;

ALTER TABLE import_batches DROP CONSTRAINT fk_import_batches_duplicate;
ALTER TABLE import_batches
    ADD CONSTRAINT fk_import_batches_duplicate
        FOREIGN KEY (company_id, duplicate_of_batch_id)
        REFERENCES import_batches (company_id, batch_id) ON DELETE CASCADE;
