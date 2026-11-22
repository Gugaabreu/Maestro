# Demonstracao NexoCode reproduzivel

Cada Docker Compose local tem seu proprio volume PostgreSQL. Clonar ou atualizar
o Git nao transfere alteracoes feitas pela interface. Este procedimento aplica
a mesma demonstracao sintetica em cada computador sem versionar senhas.

1. Configure `backend/.env` conforme o ambiente local. Defina uma senha de
   bootstrap forte em `AUTH_BOOTSTRAP_ADMIN_PASSWORD`. Compartilhe-a com a equipe
   por um canal privado; **nao** inclua o valor no Git.
2. Instale Python e as dependencias fixadas em
   `sprints/Sprint4/SUI-376/requirements.txt`. Exemplo:
   `python -m pip install -r sprints/Sprint4/SUI-376/requirements.txt`.
3. Na raiz do repositorio, execute
   `./scripts/environment/Apply-NexoCodeDemo.ps1`.

Contas demonstrativas em C01 (todas usam a senha do bootstrap **daquele banco**):

| Papel | Email | Registro existente |
| --- | --- | --- |
| Admin da empresa | `admin.demo@nexocode.local` | `C01-E0002` |
| Gestor | `gestor.demo@nexocode.local` | `C01-E0007` |
| Colaborador | `colaborador205.demo@nexocode.local` | `C01-E0205` |

O script aplica tarefas sinteticas de abril de 2026, inclusive o par comparavel
do colaborador 205; publica os perfis por eixos ate julho de 2026 com o pipeline
auditado; adiciona avaliacoes sinteticas de utilidade somente para Dados e Analytics
(C01-D05), vinculadas a chamadas existentes e respeitando a cobertura da MET-11;
e publica as recomendacoes do periodo. As etapas podem ser repetidas.
Nao executa `docker compose down --volumes` e nao altera as chamadas originais.

Para reproduzir **alteracoes feitas depois pela interface do admin** em outro
computador, transforme-as em uma nova carga versionada e revisada. Se a equipe
quiser que essas alteracoes aparecam automaticamente para todos, use uma unica
implantacao do MAESTRO com banco PostgreSQL compartilhado. Nessa modalidade,
nao executem esta carga local sobre o banco compartilhado sem planejar a
implantacao e o backup.
