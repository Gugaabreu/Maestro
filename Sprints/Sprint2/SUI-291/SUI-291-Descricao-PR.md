## Task do Jira

[SUI-291](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-291)

## O que foi implementado?

Foi implementada a administração de políticas de governança de uso de IA por tenant, integrada ao Gateway antes da chamada ao provedor externo.

O `PLATFORM_ADMIN` pode criar, listar, consultar e atualizar políticas pelos endpoints de `/api/v1/empresas/{empresaId}/politicas-ia`. Os perfis `MANAGER` e `COLLABORATOR` não possuem permissão administrativa e recebem HTTP 403 ao tentar alterar essas configurações.

As políticas suportam vigência, status e escopo opcional por ferramenta/modelo, com os seguintes tipos de regra:

- limite máximo de tokens de saída por chamada;
- limite de custo estimado em USD por chamada;
- bloqueio por categoria de risco.

O Gateway consulta as políticas ativas diretamente no banco, sem cache, para que alterações no catálogo ou nas políticas produzam efeito imediato. Quando uma chamada viola uma regra ativa, ela é bloqueada antes de alcançar o provedor e retorna HTTP 403 com o código `POLITICA_DE_IA_VIOLADA`.

Cada bloqueio gera um alerta persistente com tenant, usuário, política/regra, data e categoria. O alerta não armazena prompt, resposta, JWT, tokens de autenticação ou chaves de API. A consulta e a resolução desses alertas permanecem fora do escopo desta task e serão tratadas na SUI-347.

Também foram implementados:

- migration Flyway `V21__create_ai_governance_policies_and_alerts.sql`;
- tabelas, relacionamentos, constraints e índices para políticas e alertas;
- validação dos contratos e combinações de campos das políticas;
- isolamento das políticas por empresa;
- avaliação de autorização do modelo e das políticas antes da execução externa;
- registro transacional do alerta mesmo quando o fluxo principal é bloqueado;
- tratamento padronizado dos erros HTTP 400, 403 e 404;
- atualização da documentação do Gateway e criação do contrato de políticas de IA;
- testes automatizados para política permitida, política violada, alteração não autorizada e efeito imediato da alteração.

## Como testar?

1. Acesse a pasta `backend`, configure o JDK 25 e execute os testes focados da task:

   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
   .\mvnw.cmd '-Dtest=CatalogoModelosEndpointTests,LayerArchitectureTests' test
   ```

2. Verifique o resultado esperado dos testes focados:

   ```text
   Tests run: 10, Failures: 0, Errors: 0, Skipped: 0
   BUILD SUCCESS
   ```

3. Execute a suíte completa do backend antes de enviar o Pull Request:

   ```powershell
   .\mvnw.cmd test
   ```

4. Para validar o esquema em uma base PostgreSQL descartável, configure as variáveis de conexão e execute:

   ```powershell
   .\mvnw.cmd -Ppostgres-integration verify
   ```

   Verifique a aplicação da migration V21 e a existência das tabelas `ai_governance_policies` e `ai_governance_alerts`.

5. Inicie a aplicação e autentique um usuário `PLATFORM_ADMIN`. Crie uma política por:

   ```http
   POST /api/v1/empresas/{empresaId}/politicas-ia
   Authorization: Bearer {token}
   Content-Type: application/json
   ```

   Exemplo de corpo:

   ```json
   {
     "nome": "Limite de tokens por chamada",
     "tipoRegra": "LIMITE_TOKENS_SAIDA",
     "ferramentaId": "OPENAI",
     "modeloId": "GPT-4O-MINI",
     "maximoTokensSaida": 2000,
     "inicioVigencia": "2026-09-23T00:00:00Z",
     "fimVigencia": null,
     "status": "ATIVA"
   }
   ```

   Verifique HTTP 201 e consulte a política pelos endpoints `GET` da mesma rota.

6. Faça uma solicitação ao Gateway usando o modelo autorizado e um valor dentro do limite. Verifique que a chamada é permitida e segue para o provedor configurado.

7. Faça uma nova solicitação com `maximoTokensSaida` superior ao permitido. Verifique:

   - HTTP 403 com código `POLITICA_DE_IA_VIOLADA`;
   - nenhuma chamada enviada ao provedor externo;
   - criação de um registro em `ai_governance_alerts`;
   - ausência de conteúdo do prompt e de credenciais no alerta.

8. Altere a política com `PUT /api/v1/empresas/{empresaId}/politicas-ia/{politicaId}` e repita a solicitação. Verifique que o novo limite é considerado imediatamente.

9. Tente criar ou alterar uma política com um token de `MANAGER` ou `COLLABORATOR`. Verifique HTTP 403 e confirme que nenhum registro foi criado ou modificado.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação
