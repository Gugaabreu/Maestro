## Task do Jira

[SUI-340](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-340)

## O que foi implementado?

Foram implementadas verificações técnicas de segurança para o MVP, incluindo:

- teste de persistência de senhas com BCrypt, sem armazenamento recuperável em texto claro;
- validação de bloqueio por perfil insuficiente e de acesso cross-tenant;
- verificação de que operações negadas não produzem persistência indevida;
- testes contra exposição de senha, JWT completo, chave de API, prompt, resposta integral e stack trace em logs, respostas e auditoria;
- inspeção da existência e do esquema das tabelas de auditoria;
- runner consolidado para execução da suíte de segurança e integração opcional com PostgreSQL;
- script para validar HTTPS, certificado, TLS moderno, fluxos autenticados e bloqueio ou redirecionamento da entrada HTTP no ambiente de homologação;
- geração de evidência estruturada em JSON com estados `PASSED`, `SKIPPED` e `PENDING`;
- documentação do gate para achados críticos e do processo de aceite formal de risco.

A validação local foi concluída. A inspeção HTTPS/TLS real permanece registrada como `PENDING` porque o ambiente de homologação ainda não foi publicado.

## Como testar?

1. Na raiz do repositório, execute a suíte local de segurança:

   ```powershell
   ./scripts/security/Test-MvpSecurity.ps1 `
     -OutputPath Sprints/Sprint2/SUI-340/evidencias/sui-340-local-result.json
   ```

2. Verifique que os 50 testes terminam sem falhas e que o JSON apresenta `automatedSecurityTests` como `PASSED`. Enquanto não houver homologação, o estado geral deve permanecer `PENDING`, e não `SUCCESS`.

3. No Pull Request, confirme que os workflows `Java 25 build` e `Database integration` foram aprovados. O segundo executa o perfil `postgres-integration` contra um PostgreSQL 17 descartável.

4. Quando o ambiente de homologação for publicado, execute:

   ```powershell
   ./scripts/security/Test-MvpSecurity.ps1 `
     -HomologationBaseUrl https://URL-DA-HOMOLOGACAO `
     -HttpBaseUrl http://URL-HTTP-DA-HOMOLOGACAO `
     -RequireTls `
     -OutputPath Sprints/Sprint2/SUI-340/evidencias/sui-340-homologacao.json
   ```

5. Verifique que o certificado é confiável e válido, que TLS 1.2 ou 1.3 é negociado, que login, refresh e endpoint protegido respondem por HTTPS e que a entrada HTTP está bloqueada ou redireciona para HTTPS.

6. Confirme a rejeição de TLS 1.0/1.1 pela configuração do proxy/ingress ou por scanner TLS aplicado ao servidor publicado e anexe a evidência à task.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [ ] A task atende aos critérios de aceitação — pendente apenas da validação HTTPS/TLS no ambiente de homologação publicado
