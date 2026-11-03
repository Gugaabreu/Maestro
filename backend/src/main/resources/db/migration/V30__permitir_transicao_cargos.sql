-- Preserva os textos existentes durante a transição para o catálogo de cargos.
ALTER TABLE employees ALTER COLUMN job_role DROP NOT NULL;
