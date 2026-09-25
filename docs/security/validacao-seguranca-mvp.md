# Validação técnica de segurança do MVP — SUI-340

## Objetivo e escopo

Esta evidência consolida verificações técnicas executáveis sobre armazenamento de senhas, RBAC, isolamento multi-tenant, minimização de logs e auditoria e transporte TLS. Ela complementa a análise estática existente e não autoriza testes destrutivos, exploração de indisponibilidade ou uso de dados reais.

## Execução automatizada

Na raiz do repositório:

```powershell
./scripts/security/Test-MvpSecurity.ps1 `
  -OutputPath artifacts/security/sui-340-result.json
```

Sem uma URL de homologação, o executor retorna estado geral `PENDING`, embora
os testes locais possam retornar `PASSED`. Use `-RequireTls` no gate de
homologação para encerrar com erro enquanto a verificação TLS estiver pendente.

O comando executa testes de integração para:

- hash BCrypt persistido e validação pelo `PasswordEncoder` configurado;
- bloqueio por perfil insuficiente sem persistência da operação negada;
- bloqueio de leitura e alteração cross-tenant por manipulação de IDs;
- ausência de senha, JWT completo, chave de API, prompt e resposta integral em logs, respostas e payloads de auditoria;
- ausência de colunas destinadas a conteúdo sensível integral nas estruturas de auditoria de autenticação, Gateway, alertas e importações;
- correlação segura de erros, sem stack trace no contrato HTTP.

Também é possível executar diretamente:

```powershell
cd backend
mvn "-Dtest=SegurancaTecnicaMvpTests,CadastroUsuarioRbacBddTests,RbacMultiTenantEndpointTests,TraceIdLoggingIntegrationTests,StructuredLoggingOutputTests,MetadadoUsoIaPersistenceTests,AlertasFinOpsEndpointTests,ImportacaoEndpointTests" test
```

## Verificação de HTTPS/TLS em homologação

Quando o ambiente estiver publicado, executar:

```powershell
./scripts/security/Test-MvpSecurity.ps1 -HomologationBaseUrl https://URL-DA-HOMOLOGACAO
```

Se o endpoint HTTP usar endereço ou porta diferente, informe-o explicitamente:

```powershell
./scripts/security/Test-MvpSecurity.ps1 `
  -HomologationBaseUrl https://URL-DA-HOMOLOGACAO `
  -HttpBaseUrl http://URL-HTTP-DA-HOMOLOGACAO `
  -RequireTls `
  -OutputPath artifacts/security/sui-340-result.json
```

Ou somente a inspeção do transporte:

```powershell
./scripts/security/Test-HomologationTls.ps1 -BaseUrl https://URL-DA-HOMOLOGACAO
```

O verificador rejeita URL sem HTTPS, certificado inválido ou expirado e
aceitação de TLS 1.0/1.1. O handshake possui timeout e exige negociação por TLS
1.2 ou 1.3. A validação moderna usa a cadeia de confiança padrão da máquina,
verificação de revogação e não desabilita a conferência de hostname ou
certificado. O script também acessa login, refresh e um endpoint protegido por
HTTPS, esperando rejeição 4xx para credenciais descartáveis, e confirma que a
entrada HTTP está bloqueada ou redireciona para HTTPS.

A falha local do handshake TLS 1.0/1.1 é registrada como
`CLIENT_HANDSHAKE_REJECTED`, pois também pode decorrer de bloqueio no sistema
operacional cliente. Na homologação, a rejeição pelo servidor deve ser
confirmada pela configuração do proxy/ingress ou por um scanner TLS executado
contra o endereço publicado; somente então o requisito pode ser encerrado.

Além do script, a homologação deve confirmar que login, renovação de token e todos os endpoints autenticados são acessíveis exclusivamente por HTTPS. Caso exista uma porta HTTP pública, ela deve apenas redirecionar para HTTPS ou permanecer bloqueada. A aplicação deve ficar atrás de proxy confiável, sem exposição direta da porta interna do backend.

## Integração com PostgreSQL

Para incluir as verificações do banco real em uma base descartável já
configurada pelas variáveis de ambiente do perfil `postgres-integration`:

```powershell
./scripts/security/Test-MvpSecurity.ps1 -IncludePostgreSql
```

Essa opção executa `mvn -Ppostgres-integration verify`, incluindo
`RbacMultiTenantPostgreSqlIT`. Sem a opção, o relatório registra a integração
PostgreSQL como `SKIPPED`, nunca como aprovada.

O workflow `database-integration.yml` já executa esse mesmo perfil contra um
PostgreSQL 17 descartável em pull requests que alteram o backend. O workflow
`java-25-build.yml` executa a suíte completa, incluindo os testes desta task;
falhas nesses testes bloqueiam os respectivos checks do PR.

O parâmetro `-OutputPath` grava um JSON independente dos logs do Maven. O
arquivo contém somente estados, timestamps e resultados técnicos, sem
credenciais ou dados sensíveis.

## Matriz de evidências

| Critério | Evidência | Situação atual |
|---|---|---|
| HTTPS/TLS nos fluxos autenticados | `Test-HomologationTls.ps1` e inspeção do ambiente implantado | **Pendente de ambiente publicado** |
| Senhas não recuperáveis em texto claro | `SegurancaTecnicaMvpTests` e `CadastroUsuarioRbacBddTests` | Automatizado |
| Bloqueio cross-tenant e por perfil | `RbacMultiTenantEndpointTests`, `CadastroUsuarioRbacBddTests` e, com `-IncludePostgreSql`, `RbacMultiTenantPostgreSqlIT` | Automatizado em H2; PostgreSQL condicionado à base descartável |
| Ausência de segredos em logs e auditoria | `SegurancaTecnicaMvpTests`, `TraceIdLoggingIntegrationTests`, `StructuredLoggingOutputTests` e `MetadadoUsoIaPersistenceTests` | Automatizado |
| Achados críticos bloqueiam aprovação | gate descrito abaixo | Aplicável ao PR e à homologação |

## Gate de aprovação e risco

Um achado crítico mantém a task e o release bloqueados até ocorrer uma destas condições:

1. a correção é implementada e a evidência técnica passa novamente; ou
2. o risco é formalmente aceito no Jira/ADR por responsável identificado, com justificativa, impacto, controles compensatórios e prazo de tratamento.

Não é permitido classificar um teste não executado como aprovado. Enquanto não houver ambiente publicado, o critério de HTTPS/TLS permanece pendente e deve ser concluído antes da homologação final do MVP.

## Registro de achados

| ID | Severidade | Descrição | Situação | Evidência/decisão |
|---|---|---|---|---|
| SUI340-ENV-001 | Informativa | Ambiente de homologação ainda não publicado; TLS real não pôde ser inspecionado. | Pendente | Executar o script após a publicação. |

## Execução registrada

Em 24/09/2026, a suíte completa do backend foi executada com Java 25.0.2 e Maven 3.9.12: **385 testes, 0 falhas, 0 erros e 0 ignorados**. Nenhum achado crítico foi identificado nessa execução.

O resultado da futura inspeção TLS deve ser registrado no PR ou na própria task do Jira. Até essa execução, o critério de transporte permanece pendente e não deve ser declarado como aprovado.
