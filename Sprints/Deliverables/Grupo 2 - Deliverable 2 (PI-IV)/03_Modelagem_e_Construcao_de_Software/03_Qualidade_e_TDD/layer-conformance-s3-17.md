# S3.17 — Conformidade das camadas arquiteturais

## Escopo e método

A verificação considera as classes de produção abaixo de
`espm.qsoftaigovernance` e usa o ArchUnit como quality gate executado pela
suíte Maven. A análise combina regras automatizadas com a inspeção dos imports
entre contextos. A posição física de um arquivo não foi tratada como evidência
suficiente: a decisão considera suas dependências e seu papel arquitetural.

## Baseline

Antes da task, `LayerArchitectureTests` possuía quatro regras e passava com
quatro testes:

| Proteção existente | Resultado inicial |
| --- | --- |
| Ausência de ciclos entre contextos | Conforme |
| Fluxo Interfaces → Application → Domain, com Infrastructure como adaptador | Conforme |
| Classes dos contextos localizadas em uma das quatro camadas | Conforme |
| Domínio independente de camadas externas, Spring e Jakarta | Conforme |

O baseline não verificava diretamente a independência de `application`, o
isolamento de `interfaces`, a localização de controllers e entidades JPA nem a
fronteira pública entre contextos.

## Mapa de conformidade final

| Regra | Evidência automatizada | Resultado | Decisão |
| --- | --- | --- | --- |
| `domain` não depende de camadas externas ou frameworks | `DOMINIO_NAO_DEVE_DEPENDER_DE_CAMADAS_EXTERNAS` | Conforme | Mantida |
| `application` não depende de `interfaces` ou `infrastructure` | `APLICACAO_NAO_DEVE_DEPENDER_DE_ADAPTADORES` | Conforme | Nova proteção |
| `interfaces` não depende de `infrastructure` | `INTERFACES_NAO_DEVEM_DEPENDER_DE_INFRAESTRUTURA` | Conforme | Nova proteção |
| Fluxo entre as quatro camadas é respeitado | `CAMADAS_DEVEM_RESPEITAR_O_FLUXO` | Conforme | Mantida |
| Classes dos contextos pertencem a uma camada conhecida | `CLASSES_DOS_MODULOS_DEVEM_PERTENCER_A_UMA_CAMADA` | Conforme | Mantida |
| Controllers ficam em `interfaces` | `CONTROLLERS_DEVEM_FICAR_EM_INTERFACES` | Conforme | Nova proteção |
| Classes terminadas em `Controller` declaram `@RestController` | `CONTROLLERS_DEVEM_DECLARAR_O_ESTEREOTIPO_HTTP` | Conforme | Nova proteção |
| Entidades JPA ficam em `infrastructure` | `ENTIDADES_JPA_DEVEM_FICAR_EM_INFRAESTRUTURA` | Conforme | Nova proteção |
| Contextos não formam ciclos | `MODULOS_NAO_DEVEM_TER_CICLOS` | Conforme | Mantida |
| Outro contexto é acessado apenas pelo pacote público `application` | `CONTEXTOS_DEVEM_USAR_APENAS_CONTRATOS_PUBLICOS` | Conforme | Nova proteção |

Resultado final: dez regras aprovadas, sem violações críticas confirmadas.

## Dependências entre contextos

Foram encontrados acessos entre `gatewayia`, `governanca`, `identidade`,
`ingestao` e `organizacao`. Todos apontam para contratos no pacote público
`application` do contexto de destino. Não foram encontrados acessos cruzados a:

- `application.internal`;
- `application.spi`;
- `domain`;
- `interfaces`;
- `infrastructure`.

A nova condição do ArchUnit determina o contexto de origem e de destino de
cada dependência direta. Quando eles diferem, somente o pacote exato
`<contexto>.application` é aceito. Assim, uma futura dependência para detalhes
internos de outro contexto reprovará o build.

## Exceções e classificações

| Achado | Classificação | Justificativa e controle |
| --- | --- | --- |
| `QsoftAiGovernanceApplication` fica no pacote raiz | Exceção legítima | É a composition root do Spring Boot, não uma classe de regra de negócio. A regra de localização incide sobre classes internas aos contextos. |
| Serviços em `application.internal` usam `@Service` e `@Transactional`; casos pontuais usam `@Value` ou `@Autowired` | Exceção arquitetural aceita | As anotações realizam composição e fronteira transacional. As classes continuam dependendo de contratos e portas, sem conhecer implementações de JDBC, HTTP ou outros adapters. O domínio permanece totalmente independente de frameworks. |
| Módulos ainda sem implementação contêm somente `package-info.java` | Falso positivo descartado | Arquivos de documentação de pacote não representam classes de produção e já são excluídos da regra de localização. |
| Contratos públicos de um contexto são consumidos por outro | Conforme | A integração ocorre pelo pacote público `application`, nunca por internals ou adapters. |

Não foram adicionadas exceções por nome de classe ou arquivo para fazer os
testes passarem. As duas exceções descritas acima representam decisões de
arquitetura explícitas e possuem limites verificáveis.

## Efeito no pipeline

`LayerArchitectureTests` segue o padrão de descoberta do Surefire e, portanto,
é executado por `mvn clean verify`, comando usado pelo estágio de backend do
Jenkins. Qualquer violação das dez regras gera falha de teste e interrompe o
pipeline antes da publicação dos relatórios de cobertura.

## Evidências de validação

- Baseline: 4 testes arquiteturais, 0 falhas.
- Após a ampliação: 10 testes arquiteturais, 0 falhas.
- Nenhuma alteração em API, persistência, RBAC ou isolamento multiempresa foi
  necessária, pois a auditoria não confirmou violações críticas existentes.
- A execução local de `mvn clean verify` compilou 285 classes de produção e 78
  classes de teste, mas foi interrompida na suíte completa por uma limitação do
  ambiente Windows: a construção de `java.net.http.HttpClient` falhou com
  `Unable to establish loopback connection`. O erro de infraestrutura provocou
  285 erros derivados entre 719 testes, sem falha de asserção e sem relação com
  as regras do ArchUnit.
- O build completo e os quality gates de cobertura devem ser confirmados pelo
  Jenkins e vinculados à SUI-369.

## Follow-ups

Não foi identificada dívida crítica que exija desmembramento imediato. Caso a
equipe decida tornar `application` totalmente independente do Spring, essa
mudança deve ser tratada em task própria, pois envolve mover composição e
transações de diversos serviços e excede o limite de oito pontos desta task.
