# Cobertura do backend no CI

## Execução

No diretório `backend`, com JDK 25 e Maven 3.9.12 ou superior:

```powershell
.\mvnw.cmd -B clean verify
```

O comando executa os testes, produz `target/site/jacoco/index.html` e
`target/site/jacoco/jacoco.xml` e exige pelo menos 86% de linhas e 90% de branches.
Os limites estão nas propriedades `coverage.minimum.line` e
`coverage.minimum.branch` do `pom.xml`. O comando `test` sozinho não verifica
esses limites; use `verify` para reproduzir a integração contínua.

O requisito da Sprint 3 é de pelo menos 80% de linhas. O projeto mantém o limite
mais rigoroso de 86% para preservar a margem já alcançada e impedir regressões.
Para branches, o incremento S3.16 elevou o requisito e o quality gate para 90%.

## Escopo e exclusões

- O JaCoCo mede todas as classes compiladas de `backend/src/main/java` que possuem
  código executável.
- Não há configuração de `excludes` no plugin JaCoCo.
- Código gerado, migrations SQL, arquivos de configuração e `package-info.java`
  não são removidos por uma lista artificial para elevar o percentual; eles não
  representam classes produtivas executáveis no relatório.
- Testes devem verificar comportamento observável. Executar linhas sem validar
  resultado, autorização, persistência ou erro não é aceito como estratégia de
  cobertura.

## GitHub Actions

O workflow `.github/workflows/java-25-build.yml` executa `clean verify`, portanto
o mesmo `jacoco:check` usado localmente reprova o build abaixo dos limites do
`pom.xml`. Ao final, mesmo em caso de falha, o workflow tenta publicar o artefato
`backend-jacoco-report`, contendo o relatório HTML/XML/CSV do JaCoCo e os
relatórios do Surefire. O artefato é mantido por 14 dias.

No Jenkins, o job deve usar Pipeline script from SCM, a credencial já existente
`github-maestro-read`, Script Path `Jenkinsfile` e a branch desejada.
Durante a validação deste trabalho, a branch é `*/Jenkins`.

O pipeline publica testes JUnit, cobertura e os arquivos do relatório.
São necessários Pipeline, Git, JUnit, Coverage e Forensics API
(`discoverReferenceBuild`). Os passos de frontend usam Node/npm; nenhum teste
novo precisa de chave de provedor ou chamada externa à OpenAI.

## Travamento e histórico

- Maven reprova cobertura inferior a 86% de linhas ou 90% de branches.
- Jenkins aplica os mesmos mínimos e reprova queda de linhas ou branches em
  relação ao build de referência encontrado por `discoverReferenceBuild()`.
- O primeiro build de um job sem referência só oferece a comparação absoluta;
  a comparação de evolução depende de um relatório anterior utilizável.
- Relatório ausente ou inválido é falha de pipeline.
- A cobertura é somente do backend Java. Os testes de frontend continuam
  executando no pipeline, mas não entram nesses percentuais.
- Não foram adicionadas exclusões de classes para elevar a cobertura.

## Cenários acrescentados

| Teste | Comportamento protegido |
|---|---|
| `MetricasJpaPersistenceTests` | Persistir, limpar o contexto e reler as cinco entidades; campos opcionais, datas e decimais |
| `MetricasOperacionaisTests` | Valores negativos ignorados, zeros registrados, contador não negativo e categorias de alerta |
| `PoliticasIaJdbcServiceTests` | CRUD, isolamento por empresa, vigência, custo desconhecido, limites inclusivos e alerta de violação |
| `OpenAiPropertiesTests` | URLs e limites de configuração, ausência e sigilo da credencial |
| `OpenAiResponsesAdapterTests` | Erros HTTP, quota, retentativas, respostas parciais, contadores inválidos e motivos de interrupção |
| `GatewayContratosTests` | Solicitações, estados de resposta, consistência dos tokens e precisão monetária |
| `MetadadoUsoIaValidacaoTests` | Coerência dos estados, precisão e descarte de identificadores externos inadequados |
| `ValidacaoConsultasGatewayTests` | Entradas inválidas rejeitadas antes de consultar ou bloquear registros |
| `CatalogoModelosJdbcServiceTests` | Existência de empresa/modelo, autorização e preços parcialmente disponíveis |
| `EscopoEmpresaJwtServiceTests` | RBAC, isolamento cross-tenant, papéis permitidos e negados, departamento, funcionário e falha segura da auditoria |
| `AutenticacaoServiceBranchTests` | Login, bloqueio, senha fora do limite, refresh, revogação, logout, origem ausente e configurações inválidas |

Os testes JPA usam H2 com migrations e rollback por teste. O round-trip é
verificado depois de `flush` e `clear`, evitando que o cache de primeiro nível
mascare problemas de mapeamento. Isso não substitui os perfis de integração
PostgreSQL já existentes. Os testes JDBC de políticas usam um relógio fixo e
participam da transação de teste; os testes de endpoints existentes continuam
protegendo o fluxo via Spring.

## Baseline e continuidade

| Referência | Testes | Linhas | Branches | Situação |
|---|---:|---:|---:|---|
| Jenkins #6, antes da ampliação | 392 | 83,60% | 66,14% | Linhas acima de 80%, branches abaixo do gate atual |
| Primeira execução completa após a ampliação | 563 | 87,86% | 75,23% | Aprovada nos gates de 86% e 70% |
| Baseline da S3.13 | 563 | 87,86% | 75,23% | Referência anterior à elevação do gate de branches para 80% |
| Jenkins #6 após primeira ampliação da S3.13 | — | — | 77,24% (1503/1946) | Abaixo do gate; faltavam 54 branches cobertos |
| Jenkins #7 após segunda ampliação da S3.13 | — | 89,03% | 79,34% | Abaixo do gate por aproximadamente 13 branches |

A ampliação final do catálogo deve ser comparada usando o relatório de uma nova
execução `clean verify`, sem acumular resultados de execuções parciais. O XML e
o CSV do artefato são as fontes oficiais para registrar novos baselines.

As cinco entidades de métricas passaram de 0% para 100% de linhas.
`MetricasOperacionais` e `OpenAiProperties` atingiram 100% de branches;
`PoliticasIaJdbcService`, 98,98%; `OpenAiResponsesAdapter`, 85%.

Na S3.13, testes unitários direcionados passaram a cobrir 88 branches de
`EscopoEmpresaJwtService` e 72 branches de `AutenticacaoService`. O percentual
global oficial deve ser registrado a partir do próximo `clean verify` do Jenkins,
sem somar relatórios de execuções parciais. Ainda existem caminhos não exercitados;
administração de usuários e resiliência permanecem como prioridades. Refatorações
de serviços complexos devem ser feitas
em mudanças próprias, protegidas pelos novos testes. Complexidade somada por
arquivo não deve ser interpretada como complexidade de um único método.

Após o Jenkins #6 registrar 77,24%, foram acrescentados testes direcionados para
`AdministrarUsuarioService` e `EstruturaOrganizacionalService`. A execução unitária
passou a exercitar 53 e 36 branches dessas classes, respectivamente. Esses 89
caminhos adicionais oferecem margem sobre os 54 que faltavam; o percentual global
continua sujeito à confirmação por uma nova execução completa do Jenkins.

Após o Jenkins #7 registrar 79,34%, foram cobertos mais 15 branches que ainda
faltavam em `AdministrarUsuarioService` e `EstruturaOrganizacionalService`, além
de 34 caminhos direcionados de `GerenciarMeuPerfilService`. A validação local
das três suítes executou 39 testes sem falhas. O resultado oficial permanece o
da próxima execução completa do Jenkins.

Para testar o próprio bloqueio sem modificar a configuração versionada, depois
de gerar o relatório:

```powershell
.\mvnw.cmd -B jacoco:check@jacoco-check '-Dcoverage.minimum.line=1.00'
```

Com cobertura abaixo de 100%, esse comando deve terminar em `BUILD FAILURE`.
