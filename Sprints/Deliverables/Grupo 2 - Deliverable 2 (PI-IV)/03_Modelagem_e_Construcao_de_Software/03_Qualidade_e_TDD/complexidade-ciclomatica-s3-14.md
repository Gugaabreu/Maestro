# S3.14 — Redução de complexidade ciclomática

## Critério e ferramenta

O baseline e a medição final utilizam o contador `COMPLEXITY` do relatório XML
do JaCoCo em `backend/target/site/jacoco/jacoco.xml`. Foi adotado o máximo 10
definido na S3.14 e configurado um quality gate por método no
`jacoco-maven-plugin`. O `verify` agora falha quando qualquer método ou
construtor ultrapassa esse limite.

A complexidade total de cada método corresponde à soma dos valores `missed` e
`covered` do respectivo contador. A cobertura dos testes não altera esse total.

## Hotspots selecionados

| Método | Antes | Depois | Maior método extraído | Decisão de refatoração |
|---|---:|---:|---:|---|
| `PoliticasIaJdbcService.validar` | 28 | 1 | 8 | Separação entre contrato básico, escopo ferramenta/modelo e validação específica por tipo de regra |
| `CsvMvpParser.lerCsv` | 23 | 5 | 8 | Extração do estado do parser e das transições de campo, linha e aspas |
| `ConsultarAlertasFinOpsService.validar` | 16 | 2 | 8 | Guard clauses independentes para empresa, paginação, filtros e período |

Todos os métodos selecionados ficaram abaixo do limite 10. Os métodos auxiliares
criados para distribuir as decisões também ficaram no limite; portanto, a
complexidade não foi apenas deslocada para outra função extensa.

## Varredura global

Depois dos três hotspots iniciais, a inspeção completa encontrou outros 15
métodos e construtores acima de 10. Foram refatoradas validações de domínio,
autenticação, JWT, filtro de importação, fluxo de importação, integração OpenAI,
normalização organizacional e persistência de alertas.

Resultado final obtido a partir do XML JaCoCo recriado após `clean`:

- 1.369 métodos e construtores analisados;
- zero itens com complexidade maior que 10;
- maior complexidade final: 10;
- seis itens no limite 10, todos protegidos pelo novo quality gate.

O gate usa `element=METHOD`, `counter=COMPLEXITY`, `value=TOTALCOUNT` e
`maximum=10`. Isso também abrange construtores, que aparecem como `<init>` no
relatório JaCoCo.

## Preservação de comportamento

- APIs públicas, DTOs, exceções, mensagens, consultas SQL e persistência não
  foram alterados.
- O parser mantém suporte a campos entre aspas, aspas escapadas, CRLF, limites
  de registros e os mesmos erros para CSV malformado.
- Políticas mantêm as combinações válidas e inválidas para tokens, custo e risco,
  incluindo vigência e escopo opcional por ferramenta/modelo.
- Alertas mantêm os limites de paginação e o período máximo inclusivo de 24 meses.

## Testes de caracterização

Execução direcionada:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress "-Dtest=PoliticasIaValidacaoUnitariaTests,CsvMvpParserTests,ConsultarAlertasFinOpsServiceTests" test
```

Resultado inicial: 26 testes executados, sem falhas, erros ou testes ignorados.

Após a varredura global, foram executados 139 testes unitários e de
caracterização das áreas alteradas: zero falhas, zero erros e zero ignorados. O
projeto também foi recompilado do zero com sucesso (273 arquivos de produção).

Os testes integrados preexistentes de políticas e alertas continuam sendo a
referência de regressão no Jenkins. No ambiente local, a inicialização do
contexto Spring permanece limitada pela criação do cliente HTTP do adaptador
OpenAI; essa falha ambiental acontece antes das asserções e não é causada pelas
refatorações desta task.

## Validação no CI

O Jenkins deve executar `clean verify`, publicar o relatório HTML/XML do JaCoCo
e confirmar que os gates globais de 86% de linhas e 80% de branches não
regrediram. Na mesma execução, o novo gate reprova qualquer método com
complexidade maior que 10. O relatório HTML permite abrir cada classe e
verificar a coluna `Cxty` por método.
