# SUI-286 — Implementar catálogo de modelos autorizados

## Task do Jira

[SUI-286](URL-DA-TASK-SUI-286)

> Substituir `URL-DA-TASK-SUI-286` pela URL real da tarefa no Jira antes de criar o Pull Request.

## O que foi implementado?

Foi implementado o catálogo de modelos e ferramentas de IA autorizados por empresa, incluindo:

- Endpoints para cadastrar, consultar, listar e atualizar modelos do catálogo.
- Isolamento por tenant nas consultas.
- Administração restrita ao perfil `PLATFORM_ADMIN`.
- Consulta permitida para `PLATFORM_ADMIN`, `MANAGER` e `COLLABORATOR`.
- Estados `AUTORIZADO`, `BLOQUEADO` e `INATIVO`.
- Exibição de provedor, ferramenta, modelo, família, preços e unidade `USD_POR_MIL_TOKENS`.
- Indicadores explícitos quando os preços de entrada ou saída não estiverem disponíveis.
- Validação do catálogo no Gateway antes de qualquer chamada externa.
- Autorização pela combinação completa de tenant, ferramenta, modelo interno, provedor e identificador externo.
- Aplicação imediata das alterações do catálogo, sem cache.
- Registro de tentativas bloqueadas nos metadados do Gateway.
- Migração Flyway V20 para criação da tabela `authorized_ai_models`.
- Conversão das aprovações existentes em `approved_ai_tools` para o catálogo inicial.
- Tratamento HTTP para modelo bloqueado, inexistente, cadastro duplicado e dados inválidos.
- Atualização da documentação do contrato e das regras de autorização do catálogo.
- Testes automatizados para modelos permitidos, bloqueados, inativos e inexistentes, isolamento entre tenants, RBAC, custos indisponíveis e modelos homônimos em ferramentas diferentes.

## Como testar?

1. Acesse a pasta do backend:

   ```powershell
   cd backend
   ```

2. Configure o Java 25, caso necessário:

   ```powershell
   $env:JAVA_HOME="C:\Program Files\Java\jdk-25.0.2"
   ```

3. Execute a suíte completa:

   ```powershell
   mvn test
   ```

4. Para executar apenas os testes do catálogo:

   ```powershell
   mvn -Dtest=CatalogoModelosEndpointTests test
   ```

5. Inicie a aplicação e autentique-se como `PLATFORM_ADMIN`.

6. Cadastre um modelo autorizado:

   ```http
   POST /api/v1/empresas/{empresaId}/catalogo-modelos
   Authorization: Bearer {token}
   Content-Type: application/json
   ```

   ```json
   {
     "ferramentaId": "T01",
     "modeloId": "M01",
     "status": "AUTORIZADO"
   }
   ```

7. Consulte a lista do tenant:

   ```http
   GET /api/v1/empresas/{empresaId}/catalogo-modelos
   Authorization: Bearer {token}
   ```

8. Verifique se a resposta apresenta provedor, identificadores, status, preços, indicadores de disponibilidade e unidade de custo.

9. Altere o modelo para bloqueado:

   ```http
   PUT /api/v1/empresas/{empresaId}/catalogo-modelos/{ferramentaId}/{modeloId}
   Authorization: Bearer {token}
   Content-Type: application/json
   ```

   ```json
   {
     "status": "BLOQUEADO"
   }
   ```

10. Verifique que a próxima tentativa de utilização é bloqueada antes da chamada externa.

11. Autentique-se como `MANAGER` ou `COLLABORATOR` e verifique:

    - O catálogo do próprio tenant pode ser consultado.
    - O catálogo de outro tenant retorna `403`.
    - Tentativas de cadastrar ou atualizar o catálogo retornam `403`.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação

## Evidências de validação

- Suíte Maven: 363 testes executados.
- Falhas: 0.
- Erros: 0.
- Testes específicos do catálogo aprovados.
- Testes de arquitetura aprovados.
- Validação `git diff --check` sem erros.
