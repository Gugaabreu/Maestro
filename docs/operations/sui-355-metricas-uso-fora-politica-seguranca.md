# SUI-355 — Métricas de uso fora da política e segurança

## Task do Jira

SUI-355

## O que foi implementado?

Foi implementado o caso de uso interno para cálculo das métricas MET-09 e MET-10, respeitando o isolamento por tenant e o contrato de fórmula `1.0-rc1`.

- MET-09 apresenta volume e percentual de chamadas fora da política, ponderados por `request_count` e agregados por ferramenta, departamento e regra aplicada.
- O uso somente é considerado permitido quando existe aprovação para o tenant e a ferramenta, o status é `Aprovado`, a aprovação é válida na data do uso e o departamento está explicitamente permitido.
- Ausência de aprovação ou da configuração obrigatória de departamentos aplica `deny-by-default`.
- MET-10 apresenta a quantidade de eventos de segurança por 10.000 chamadas.
- Eventos são contados individualmente por `event_id`; eventos relacionados não são deduplicados como incidentes sem um identificador confiável.
- O resultado expõe versão da fórmula, período, regra, unidade, status, cobertura e evidências agregadas.
- Períodos sem chamadas retornam a métrica como `INDISPONIVEL`, em vez de produzir uma taxa zero enganosa.
- As consultas aplicam o tenant diretamente sobre os dados de consumo, aprovações e eventos.
- Foram adicionados testes de persistência com H2 e um teste de integração incluído no perfil PostgreSQL do CI.
- O contrato, as fórmulas e as limitações da base atual foram documentados em `docs/api/metricas-seguranca.md`.

Nenhum endpoint HTTP foi criado nesta task. A exposição HTTP dessas métricas pertence à SUI-356; o caso de uso ficou disponível para essa integração posterior.

## Como testar?

1. Configure o JDK 25 e acesse a pasta `backend`:

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.2"
   cd backend
   ```

2. Execute os testes específicos da implementação e da arquitetura modular:

   ```powershell
   mvn "-Dtest=MetricasSegurancaPersistenceTests,QsoftAiGovernanceApplicationTests,LayerArchitectureTests" test
   ```

3. Verifique que os 14 testes terminam sem falhas e que os seguintes cenários são comprovados:

   - uso permitido;
   - uso bloqueado por departamento;
   - política ausente com `deny-by-default`;
   - múltiplos eventos relacionados preservados individualmente;
   - denominador sem chamadas marcado como indisponível;
   - isolamento entre tenants;
   - conformidade da arquitetura modular.

4. Execute a suíte completa do backend:

   ```powershell
   mvn test
   ```

5. Verifique o resultado esperado da suíte completa: 662 testes executados, sem falhas, erros ou testes ignorados.

6. No ambiente descartável PostgreSQL usado pelo CI, execute o perfil de integração:

   ```powershell
   mvn -Ppostgres-integration verify
   ```

7. Verifique que `MetricasSegurancaPostgreSqlIT` é executado e confirma, no PostgreSQL, o cálculo de 20% de uso fora da política e 200 eventos por 10.000 chamadas para o conjunto controlado do teste.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação

## Pontos de atenção

- O filtro departamental da MET-10 utiliza o departamento atual do funcionário, pois `security_events` ainda não armazena um snapshot do departamento na data do evento.
- A permissão equivalente a todos os departamentos exige, na estrutura atual, associações explícitas para todos eles; a tabela normalizada não possui valor curinga.
- O teste PostgreSQL foi incluído no perfil do CI e depende da base PostgreSQL descartável configurada para esse job.
