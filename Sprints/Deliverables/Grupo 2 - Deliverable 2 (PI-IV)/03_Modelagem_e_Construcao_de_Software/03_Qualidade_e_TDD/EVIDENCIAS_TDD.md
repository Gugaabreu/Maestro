# Evidências de TDD e qualidade — MAESTRO

## Estratégia aplicada

O projeto utiliza testes automatizados de unidade, integração HTTP, persistência PostgreSQL, arquitetura e contrato. As regras de negócio são exercitadas antes e depois das alterações, e a CI impede regressão por falha de teste, cobertura ou violação arquitetural.

## Evidências rastreáveis

| Prática | Evidência | Como verificar |
| --- | --- | --- |
| Testes de arquitetura antes de permitir novas dependências | `LayerArchitectureTests.java` e `QsoftAiGovernanceApplicationTests.java`. | Executar `mvn clean verify` no diretório `backend`. |
| Testes de contrato e erro da API de métricas | `metricas/interfaces/MetricasControllerTests.java`. | Valida período, filtros, respostas 4xx e ausência de campos sensíveis. |
| Testes de RBAC e isolamento multiempresa | `identidade/AutenticacaoEndpointTests.java` e `EscopoEmpresaJwtServiceTests.java`. | Exercitam bloqueios cross-user, cross-department e cross-tenant. |
| Testes de persistência e integração real | Classes `*PostgreSqlIT.java`. | Executar `mvn verify -Ppostgres-integration`. |
| Testes antes de correções de métricas | Commit `e2dc6b1` (`test(metricas): cobre filtros e períodos residuais da API`) antecede os commits de ajuste de contrato e cobertura da mesma entrega. | Histórico Git: <https://github.com/DPFNeiland/Projeto-Integrado-IV/commit/e2dc6b1>. |
| Testes orientados a qualidade | Commits `b041cc6`, `cbdc78b`, `d41f8a7` e `8d08244` registram incrementos de testes para os gates de cobertura. | Histórico Git e relatórios JaCoCo publicados pela CI. |

## Critérios de qualidade automatizados

- Spring Modulith verifica encapsulamento e dependências entre módulos.
- ArchUnit verifica camadas, ciclos e dependências proibidas.
- JaCoCo aplica gates mínimos de cobertura de linhas e branches no Maven e Jenkins.
- Jenkins publica relatório JaCoCo e executa também testes do frontend.
- GitHub Actions executa build Java, integração com PostgreSQL e smoke do ambiente Docker.

## Limite de evidência

O histórico Git e os testes versionados demonstram desenvolvimento orientado a testes em entregas representativas. Para cada nova task, a evidência esperada é: requisito/critério de aceite, teste de caracterização ou contrato, implementação mínima, refatoração e execução bem-sucedida no CI.

## Sprint 4 — Curadoria técnica e regressão

A [consolidação da SUI-387](../../../../Sprint4/SUI-387/README.md) vincula as decisões de composição do gateway OpenAI e separação da persistência do endpoint gerencial aos PRs e às execuções antes/depois. Ela registra o RED/GREEN da correção de encerramento do cliente, a caracterização já verde da rota gerencial e a lacuna de evidência de um ciclo completo RED–GREEN–REFACTOR.

O backend passou em 957 testes Maven no SHA `915ac0b3ef7f28dc51526cce6750c875da25c5fd`, com 93,22% de linhas, 90,50% de branches e complexidade máxima 10 por método ou construtor. O conteúdo do backend e da configuração de CI é idêntico no SHA de referência `1b7eea1598c05b10e87613b30c3a4aaa11faccf7`, em que foram verificados os 50 testes do BFF, os 153 do frontend e o build do frontend. [Relatório JaCoCo e resultados por camada](../../../../Sprint4/SUI-387/evidencias-candidata.zip)

A [homologação SUI-381](../../../../Sprint4/SUI-381/aceite.md) documenta a execução integrada no Compose sintético. A geração OpenAI bem-sucedida, a evidência do pipeline no SHA final e o aceite de Ícaro permanecem pendentes.
