# S3.15 — Cobertura de branches em 85%

## Baseline oficial

O baseline da task é o relatório completo publicado pelo Jenkins antes das
alterações:

| Métrica | Cobertos | Total | Percentual |
|---|---:|---:|---:|
| Branches | 1.637 | 1.999 | 81,89% |

Com o mesmo denominador, o mínimo de 85% requer 1.700 branches cobertos. Assim,
o incremento precisa exercitar ao menos 63 caminhos adicionais sem excluir
código de produção.

## Estratégia aplicada

Foram priorizados três hotspots diretamente ligados ao MVP 1:

- importação CSV: estrutura, codificação, aspas, limites, tipos, duplicidade,
  isolamento por empresa e erros de validação;
- RBAC/JWT: claims ausentes, aliases, perfis permitidos e negados, usuário
  inexistente ou inativo, cross-tenant e vínculo gerencial;
- administração de gerentes: promoção, atualização, remoção, conflitos
  organizacionais, comandos inválidos e consultas.

Os testes verificam resultados e exceções observáveis. Nenhuma exclusão foi
adicionada ao JaCoCo e o código de produção não foi alterado apenas para elevar
o percentual.

## Evidência local direcionada

Comando executado:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress "-Dtest=EscopoEmpresaJwtServiceTests,CsvMvpParserTests,GerenciarGerenteServiceBranchTests,CoverageQualityGateConfigurationTests" test jacoco:report
```

Resultado após o reforço decorrente do primeiro build do Jenkins: 99 testes,
zero falhas, zero erros e zero ignorados.

| Hotspot | Branches cobertos | Branches totais | Cobertura direcionada |
|---|---:|---:|---:|
| `CsvMvpParser` e `EstadoCsv` | 103 | 116 | 88,79% |
| `GerenciarGerenteService` | 37 | 38 | 97,37% |
| `EscopoEmpresaJwtService` | 125 | 128 | 97,66% |

Comparando relatórios direcionados durante o desenvolvimento, os novos cenários
exercitaram 114 branches adicionais: 40 no parser, 37 na gestão de gerentes e 37
no escopo JWT. Esse valor oferece margem sobre os 63 caminhos exigidos pelo
baseline, mas não substitui a medição oficial de uma execução limpa e completa.

O primeiro build completo após a implementação registrou 84,59%, uma evolução
de 2,70 pontos percentuais, mas ainda aproximadamente nove branches abaixo do
gate. Em resposta, seis cenários adicionais de autorização passaram a cobrir 17
branches residuais do escopo JWT: empresa ou papel ausente, identificador
inválido, claim incompatível, perfil divergente e acesso administrativo negado.

## Quality gates e complexidade

- `coverage.minimum.branch` foi elevado de `0.80` para `0.85` no Maven;
- o gate `BRANCH/PROJECT` do Jenkins foi elevado de `80.0` para `85.0`;
- o teste de configuração exige no mínimo 85% e impede exclusões artificiais;
- a inspeção do XML JaCoCo gerado encontrou zero métodos ou construtores com
  complexidade ciclomática acima de 10.

## Validação final no CI

O Jenkins deve executar `mvnw.cmd -B clean verify`. A task é considerada
concluída quando essa execução completa registrar pelo menos 85% de branches,
mantiver a cobertura de linhas e publicar o relatório JaCoCo. O número do build
e o resultado final devem ser acrescentados aqui e anexados à task.

No ambiente local, a suíte completa permanece limitada pela inicialização do
cliente HTTP do adaptador OpenAI (`Unable to establish loopback connection`). A
falha ocorre durante a criação do contexto Spring, antes das asserções. Por isso,
o Jenkins é a fonte oficial para a medição global e para a regressão integrada.
