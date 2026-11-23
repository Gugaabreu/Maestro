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
publica as recomendacoes do periodo; inclui as variantes de lição revisadas e prepara
as cenas de microlearning da SUI-405 para colaborador, gestor e admin. As etapas podem
ser repetidas. A fixture isolada `seed-aprendizado-demo.sql` da SUI-392 não faz parte
desta carga C01.
Nao executa `docker compose down --volumes` e nao altera as chamadas originais.

O alerta FinOps da cena administrativa é sintético. Aplique ou reaplique a carga após
a execução diária do motor FinOps (00:10 UTC) e confirme, no ensaio do dia, que ele
continua `ATIVO` antes de abrir a conta administrativa. O Compose local deixa esse
agendamento desabilitado por padrão; use `FINOPS_ALERTS_SCHEDULING_ENABLED=true` no
`backend/.env` somente quando quiser testar explicitamente o motor agendado.

Para reproduzir **alteracoes feitas depois pela interface do admin** em outro
computador, transforme-as em uma nova carga versionada e revisada. Se a equipe
quiser que essas alteracoes aparecam automaticamente para todos, use uma unica
implantacao do MAESTRO com banco PostgreSQL compartilhado. Nessa modalidade,
nao executem esta carga local sobre o banco compartilhado sem planejar a
implantacao e o backup.
