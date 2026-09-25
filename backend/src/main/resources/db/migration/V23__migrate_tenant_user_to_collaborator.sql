-- COLLABORATOR passa a ser o papel canônico do usuário corporativo comum.
-- TENANT_USER permanece temporariamente aceito pela aplicação para que access
-- tokens emitidos antes da migração continuem válidos até sua expiração.
UPDATE auth_users
SET access_role = 'COLLABORATOR'
WHERE access_role = 'TENANT_USER';

ALTER TABLE auth_users ALTER COLUMN access_role SET DEFAULT 'COLLABORATOR';
