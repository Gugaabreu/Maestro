# PostgreSQL — configuração e validação da conexão

## Objetivo

Este documento descreve como configurar o ambiente de desenvolvimento, iniciar a aplicação Spring Boot e comprovar uma operação de persistência e consulta no PostgreSQL.

O esquema físico e as entidades ORM são definidos pela T2.1 e estão documentados em [Modelo ORM e esquema físico do MVP](orm-schema.md).

## Configuração externa

O perfil padrão `dev` utiliza as seguintes variáveis:

| Variável | Obrigatória | Valor de referência |
| --- | --- | --- |
| `DB_HOST` | Não | `localhost` |
| `DB_PORT` | Não | `5432` |
| `DB_NAME` | Não | `qsoft_ai_governance` |
| `DB_USERNAME` | Sim | `qsoft_app` |
| `DB_PASSWORD` | Sim | Definida somente no ambiente local ou em cofre de segredos |
| `DB_POOL_MAX_SIZE` | Não | `10` |
| `DB_POOL_MIN_IDLE` | Não | `1` |
| `DB_CONNECTION_TIMEOUT_MS` | Não | `5000` |

O arquivo local canônico é `backend/.env`. Ao executar dentro de `backend`, ele é encontrado como `.env`; ao executar pela raiz, é encontrado como `backend/.env`. Variáveis definidas diretamente no sistema operacional ou na configuração da IDE têm precedência.

Nunca adicione uma senha real ao Git. O repositório contém apenas `backend/.env.example`; arquivos `.env` são ignorados.

## Alternativa 1 — PostgreSQL com Docker Compose

Na raiz do repositório:

```powershell
Copy-Item backend/.env.example backend/.env
```

Defina `DB_PASSWORD` no arquivo `backend/.env` e execute:

```powershell
docker compose --env-file backend/.env up -d postgres
docker compose --env-file backend/.env ps
```

O serviço deve aparecer como `healthy`. O volume `postgres_data` mantém o banco entre reinicializações.

Este Compose é exclusivo do desenvolvimento local. A imagem oficial concede privilégios administrativos ao usuário de inicialização; homologação e produção devem provisionar separadamente um usuário de aplicação com privilégios mínimos.

## Alternativa 2 — PostgreSQL instalado localmente

Conecte-se ao banco administrativo `postgres` com um usuário autorizado e execute, ajustando a senha somente no seu ambiente:

```sql
CREATE ROLE qsoft_app
    WITH LOGIN
    PASSWORD '<senha-local>';

CREATE DATABASE qsoft_ai_governance
    OWNER qsoft_app;
```

Se o banco e o usuário já existirem, não recrie-os. Configure `DB_USERNAME` e `DB_PASSWORD` com as credenciais locais correspondentes.

## Inicialização da aplicação

No diretório `backend`:

```powershell
.\mvnw.cmd spring-boot:run
```

Também é possível iniciar a partir da raiz após gerar o JAR:

```powershell
java -jar backend/target/qsoft-ai-governance.jar
```

Na inicialização, o Flyway valida e aplica as migrations pendentes. A conexão está funcional quando o log contém `Started QsoftAiGovernanceApplication` e o endpoint abaixo responde com estado `UP`:

```text
http://localhost:8080/actuator/health
```

## Build comum

```powershell
cd backend
.\mvnw.cmd clean verify
```

Os testes comuns utilizam H2 em memória com o perfil `test`. Isso mantém o build reproduzível sem substituir a validação oficial no PostgreSQL.

## Smoke test PostgreSQL

Com o PostgreSQL ativo e o `backend/.env` configurado:

```powershell
cd backend
.\mvnw.cmd -Ppostgres-integration verify
```

O teste `PostgreSqlConnectionIT`:

1. confirma que o produto conectado é PostgreSQL;
2. permite que o Flyway valide a migration oficial;
3. persiste uma empresa temporária por JPA/Hibernate;
4. limpa o contexto de persistência;
5. consulta novamente a empresa no banco;
6. reverte a transação ao final, sem manter dados de teste.

O workflow `database-integration.yml` executa esse mesmo perfil contra um PostgreSQL 17 efêmero em Pull Requests e atualizações da `main`.

Para validar apenas a criação e as restrições do esquema da T2.1, utilize o perfil separado:

```powershell
.\mvnw.cmd -Ppostgresql-schema verify
```

## Configuração na IDE

O `backend/.env` é carregado automaticamente quando o diretório de trabalho é a raiz do repositório ou `backend`. Como alternativa, configure `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` e `DB_PASSWORD` nas variáveis de ambiente da execução.

Não configure valores como `DB_USERNAME=${DB_USERNAME}` na IDE. Nesse caso, o texto do placeholder seria enviado ao PostgreSQL como nome do usuário.

## Solução de problemas

### SQL State 28P01

Indica falha de autenticação. Confirme usuário, senha e se o `.env` está em um dos diretórios suportados.

### URL JDBC configurada manualmente

Se `spring.datasource.url` for configurada diretamente na IDE, a URL Java precisa começar com:

```text
jdbc:postgresql://
```

Uma URL iniciada somente por `postgresql://` não é aceita pelo driver JDBC.

### Conflito de checksum do Flyway

Não edite migrations já aplicadas nem use no desenvolvimento um banco criado por uma migration V1 diferente. Crie um banco limpo ou restaure um backup compatível. Não utilize `flyway repair` para esconder diferenças estruturais.

#### Compatibilidade específica da configuração de recorrência (SUI-397)

Durante o desenvolvimento, duas versões locais diferentes da migration V49 chegaram a
ser aplicadas. A versão canônica agora é `V49__create_recurrence_threshold_settings.sql`;
a V50 consolida a tabela antiga `recurrence_agent_settings` na tabela canônica e copia
as configurações antes de remover a tabela antiga. Em um banco que registre a descrição
`configuracao limiar recorrencia`, não inicialize o backend diretamente: faça backup,
confirme que a tabela antiga existe e que a V50 está presente. Só então execute `flyway
repair` uma vez para alinhar o registro de histórico com a V49 canônica e inicie o backend
para a V50 executar a consolidação. Essa correção é específica para essas duas V49
conhecidas; não deve ser usada para ignorar outras diferenças de schema.

### Conexão recusada

Confirme que o serviço PostgreSQL está ativo, que `DB_HOST` e `DB_PORT` estão corretos e que o banco indicado em `DB_NAME` existe.
