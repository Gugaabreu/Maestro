# Relatório de validação técnica de segurança — SUI-340

## Escopo validado

- persistência de senhas com hash BCrypt;
- autorização por perfil e ausência de efeitos após HTTP 403;
- isolamento entre tenants por manipulação de identificadores;
- minimização de logs, respostas de erro e eventos de auditoria;
- preparação da validação HTTPS/TLS do futuro ambiente de homologação;
- gate formal para achados críticos.

## Artefatos produzidos

- `backend/src/test/java/espm/qsoftaigovernance/identidade/SegurancaTecnicaMvpTests.java`;
- `scripts/security/Test-MvpSecurity.ps1`;
- `scripts/security/Test-HomologationTls.ps1`;
- `docs/security/validacao-seguranca-mvp.md`;
- `Sprints/Sprint2/SUI-340/evidencias/sui-340-local-result.json`.

O executor diferencia `SUCCESS` de `PENDING`, pode exigir TLS por meio de
`-RequireTls`, grava evidência JSON separada com `-OutputPath` e oferece a opção
`-IncludePostgreSql` para executar o isolamento multi-tenant na base real.

## Resultado

Em 24/09/2026, a suíte completa do backend foi executada localmente com Java 25.0.2 e Maven 3.9.12:

- **385 testes executados**;
- **0 falhas**;
- **0 erros**;
- **0 testes ignorados**;
- build finalizado com `BUILD SUCCESS`.

O teste específico `SegurancaTecnicaMvpTests` também aprovou seus três cenários de hash, sanitização e inspeção do esquema das tabelas de auditoria. A validação TLS está corretamente marcada como pendente porque não existe ambiente de homologação publicado.

A inspeção de esquema também confirma a existência de todas as tabelas de
auditoria esperadas e reconhece variações de nomes potencialmente sensíveis.
Os workflows existentes executam a suíte completa e a integração PostgreSQL
descartável quando o backend é alterado. A rejeição de TLS legado ainda deverá
ser confirmada pela configuração ou scanner do servidor publicado, evitando
interpretar uma limitação do cliente como evidência conclusiva do servidor.

Após as melhorias do code review, o executor consolidado aprovou **50 testes de
segurança** e gravou uma evidência estruturada que diferencia corretamente:

- testes automatizados: `PASSED`;
- integração PostgreSQL: `SKIPPED`;
- validação TLS: `PENDING`;
- estado geral: `PENDING`.

Não foram encontrados achados de severidade crítica nas verificações automatizadas executadas. O item informativo `SUI340-ENV-001` permanece aberto exclusivamente para a inspeção do transporte no ambiente futuro.

## Decisão de aprovação

A task não deve ser considerada integralmente homologada até que a inspeção TLS seja executada no ambiente publicado. Qualquer achado crítico bloqueia a aprovação, salvo aceite formal de risco documentado no Jira ou em ADR.
