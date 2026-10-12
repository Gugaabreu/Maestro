# S3.16 — Cobertura de branches em 90%

## Baseline oficial

O baseline da SUI-367 é o relatório JaCoCo completo do commit `1736c46`,
publicado pelo Jenkins antes das alterações:

| Métrica | Cobertos | Total | Percentual |
|---|---:|---:|---:|
| Branches | 1.706 | 1.999 | 85,34% |

Com o mesmo denominador, o mínimo de 90% requer 1.800 branches cobertos. O
incremento precisa, portanto, exercitar ao menos 94 caminhos adicionais. A
medição final deve vir de uma execução limpa do Jenkins, porque o denominador
pode mudar quando o código de produção for alterado.

## Estratégia aplicada

Os testes foram orientados pelos branches residuais do XML oficial, priorizando:

- validação, paginação e estados finais da importação CSV;
- RBAC, escopo de empresa, bootstrap administrativo e auditoria;
- filtros de requisição e tratamento dos erros observáveis da importação;
- consultas de consumo e alertas FinOps, inclusive identificadores inválidos;
- objetos de valor, campos obrigatórios, limites, valores nulos e listas cheias;
- administração organizacional, vínculos gerenciais e isolamento por empresa.

Os cenários verificam retornos, exceções e interações observáveis. Não foram
adicionadas exclusões ao JaCoCo, chamadas reais de rede nem alterações de código
de produção apenas para elevar a porcentagem.

## Evidência local direcionada

As suítes novas ou ampliadas incluem:

- `FluxoImportacaoServiceBranchTests`;
- `PoliticaResilienciaOpenAiBranchTests`;
- `TentativaImportacaoFilterTests`;
- `AdministradorGlobalBootstrapBranchTests`;
- `AuditarAutorizacaoServiceBranchTests`;
- `AlertasFinanceirosTenantControllerBranchTests`;
- `OrganizacaoResidualBranchTests`;
- `RegistroConsumoIaResidualBranchTests`;
- `ResidualValueObjectBranchTests`;
- `NormalizadorBaseTratadaTests`;
- `ConsultarAlertasFinOpsServiceTests` e `ConsumoIaServiceTests`.

A execução consolidada dessas suítes e do teste do quality gate executou 73
testes, com zero falhas, zero erros e zero ignorados.

A comparação dos relatórios direcionados com o XML oficial indica pelo menos
102 branches adicionais exercitados, incluindo o reforço da política de
resiliência, oferecendo margem
sobre os 94 necessários no denominador do baseline. Essa comparação orienta a
implementação, mas não substitui o percentual global de uma execução completa.

## Quality gates e complexidade

- `coverage.minimum.branch` foi elevado de `0.85` para `0.90` no Maven;
- o gate `BRANCH/PROJECT` do Jenkins foi elevado de `85.0` para `90.0`;
- o teste de configuração exige no mínimo 90% e impede exclusões artificiais;
- permanece configurado o limite máximo de complexidade ciclomática 10 por
  método ou construtor.

## Validação final no CI

O Jenkins deve executar `mvnw.cmd -B clean verify`. A task é concluída quando a
execução completa registrar pelo menos 90% de branches, não reduzir a cobertura
de linhas, confirmar complexidade máxima 10 e publicar o relatório JaCoCo. O
número do build e o link do relatório devem ser anexados à SUI-367.

No ambiente local, a suíte completa pode ser limitada pela inicialização do
cliente HTTP do adaptador OpenAI (`Unable to establish loopback connection`). O
Jenkins permanece como fonte oficial da medição global e da regressão integrada.
