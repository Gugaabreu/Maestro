-- A restrição impede a remoção se existir colaborador sem cargo vinculado.
-- A chave estrangeira existente garante que o cargo pertença à mesma empresa.
ALTER TABLE employees ALTER COLUMN job_role_id SET NOT NULL;
ALTER TABLE employees DROP COLUMN job_role;
