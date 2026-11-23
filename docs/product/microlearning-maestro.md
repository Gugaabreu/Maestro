# Microlearning do Maestro — especificação funcional e técnica

> **Task:** SUI-389 (Sprint 5)
> **Versão:** 1.6
> **Status:** Escopo confirmado por Rodrigo em 19/11/2026. Revisão da equipe pendente.
> **Data:** 18/11/2026
> **Autor:** Rodrigo Neiland (Tech Lead) com apoio de IA
> **Libera:** SUI-390, SUI-391, SUI-392, SUI-403, SUI-404, SUI-405
> **Referências:** SUI-312, SUI-315, SUI-375 · [ADR-006](../architecture/adr/ADR-006-integracao-provedores-ia.md) · [ADR-007](../architecture/adr/ADR-007-privacidade-dados-ia.md) · [ADR-010](../architecture/adr/ADR-010-modulo-aprendizado.md) · [Contrato do Gateway](../api/gateway-ia.md) · [Políticas e alertas](../api/politicas-ia.md) · [RBAC](../api/rbac-multi-tenant.md) · [Perfil contínuo](perfil-continuo-uso-ia.md) · [Oportunidades por recorrência](../api/oportunidades-recorrencia.md)

---

## 1. Intenção e motivação

A banca apontou, em 16/11/2026, que o Maestro ainda não aplicava engenharia de prompt e sugeriu que a plataforma ensinasse por microlearning seguindo **teoria, conceito, prática e desafio**. Apontou também a ausência de um catálogo que registre quais microlearnings funcionaram e a falta de exploração do perfil administrador.

O Maestro oferece uma técnica quando encontra um sinal compatível com a lição ou quando a pessoa pede ajuda. O sinal indica uma oportunidade de prática. A rubrica mede a aplicação da técnica no exercício.

O Maestro não corrige prompts de terceiros. O colaborador não copia um prompt de uma ferramenta externa, traz ao Maestro e devolve à ferramenta — esse ciclo é ruim de usar e foi descartado. A engenharia de prompt entra como **conteúdo de aprendizagem**, praticada dentro do próprio Maestro, com dados fictícios.

A engenharia de prompt aparece, portanto, em duas camadas distintas:

| Camada | Onde vive | Para quê |
| --- | --- | --- |
| Prompt pedagógico | Interno ao Maestro, no módulo `aprendizado` | Orientar o LLM a gerar e a avaliar a lição a partir do corpus curado |
| Técnica ensinada | Conteúdo da lição apresentado ao usuário | Praticar uma técnica pertinente ao sinal ou ao pedido |

### 1.1 Cenários que originaram o escopo

| Cenário | Situação observada | Técnica ensinada |
| --- | --- | --- |
| 1 | Colaborador inseriu dado confidencial de cliente num prompt | Uso de dados fictícios e anonimização; qual política foi violada e por quê |
| 2 | Colaborador não obtém saída padronizada ao classificar reclamações | Few-shot prompting: comparação entre zero-shot e few-shot |
| 3 | Colaborador pede análise complexa e não obtém resultado satisfatório | Decomposição de problemas e prompt chaining |

Os três cenários pertencem ao tipo "melhorar e esclarecer prompts". Os tipos "insight para tomada de decisão" e "interpretação de gráficos" atendem principalmente gestor e administrador e estão especificados na Seção 4.

---

## 2. Objetivos, não objetivos e antiobjetivos

### 2.1 Objetivos

1. Estrutura única e obrigatória para toda lição: teoria, conceito, prática e desafio, com duração alvo e critério de conclusão explícitos.
2. Catálogo de lições da Sprint 5 definido por tipo e por perfil, cada uma com o gatilho que a oferece.
3. Fronteira explícita entre conteúdo curado e personalização pela IA, com a curadoria sempre como fonte.
4. Regras de avaliação da lição, com declaração do que cada medida permite e do que não permite concluir.
5. Matriz de acesso por perfil, com supressão de grupos pequenos.
6. Decisão arquitetural registrada em ADR sobre onde ficam catálogo, progresso, avaliação e integração com o gateway.

### 2.2 Não objetivos

- Corretor de prompts ou ida e volta entre o Maestro e ferramentas externas.
- LMS, trilha longa, certificação, carga horária ou emissão de certificado.
- Bloqueio punitivo, advertência ou qualquer uso disciplinar do microlearning.
- Classificador de risco de prompt: a categoria de risco continua sendo entrada, não inferência (Seção 5.2).
- Infraestrutura de eventos de domínio persistidos (Seção 7.2).
- Gatilho por perfil de uso (K-means e SOM): nenhuma das nove lições o utiliza, então o tipo foi removido em vez de ficar especificado sem uso.
- RAG com busca vetorial ou semântica (Seção 7.3).
- Geração ao vivo durante a apresentação de 24/11/2026 (Seção 8).
- Score agregado de competência, nível, medalha ou missão.
- Tradução ou internacionalização; o conteúdo é em português.

### 2.3 Antiobjetivos

Situações em que a entrega falha mesmo funcionando tecnicamente:

| Antiobjetivo | Por quê |
| --- | --- |
| A lição reproduzir, citar ou parafrasear o conteúdo do prompt que originou a ocorrência | Viola a ADR-007 e transforma o Maestro em repositório de conversa confidencial |
| A lição ser genérica ("identificamos uso inadequado de IA") | É exatamente a crítica que a banca fez ao retorno do agente de recorrência |
| Gestor ou administrador verem a resposta individual de um colaborador num desafio | Converte aprendizagem em vigilância e inviabiliza o uso honesto da ferramenta |
| Afirmar que uma lição causou melhora num indicador | Não há grupo de controle; viola o princípio de não apresentar correlação como causalidade |
| O colaborador receber lições em volume que o faça ignorá-las | Fadiga de notificação destrói a eficácia do canal (regras na Seção 5.5) |

---

## 3. Estrutura da lição

Toda lição tem exatamente quatro passos, na ordem fixa. Nenhuma lição omite um passo.

| Passo | Conteúdo | Duração alvo | Fonte |
| --- | --- | --- | --- |
| 1. Teoria | Por que isso importa: qual política da empresa, qual risco ou qual indicador está em jogo | 40 s | Curadoria |
| 2. Conceito | A técnica, nomeada e explicada em três a cinco linhas | 40 s | Curadoria |
| 3. Prática | Exemplo lado a lado, antes e depois, sempre com dados fictícios | 60 s | Molde curado, redação adaptada pela IA |
| 4. Desafio | Atividade que o colaborador executa dentro do Maestro, avaliada contra rubrica curada | 90 s | Enunciado adaptado pela IA, rubrica curada |

**Duração alvo total: 3 min 30 s.** A duração alvo é declarativa e serve à expectativa do usuário e ao desenho do conteúdo; não é cronometrada nem imposta. O tempo real de leitura não é medido.

### 3.1 Estados da oferta

| Estado | Significado | Transição |
| --- | --- | --- |
| `OFERECIDA` | O gatilho disparou e a lição está disponível ao usuário | Inicial |
| `INICIADA` | O usuário abriu o passo 1 | A partir de `OFERECIDA` |
| `CONCLUIDA` | Os quatro passos foram marcados como vistos e o desafio foi submetido e avaliado | A partir de `INICIADA` |
| `DISPENSADA` | O usuário recusou explicitamente a lição | A partir de `OFERECIDA` ou `INICIADA` |
| `EXPIRADA` | 30 dias sem interação desde a oferta | A partir de `OFERECIDA` ou `INICIADA` |

**Critério de conclusão:** os quatro passos marcados como vistos **e** o desafio submetido e avaliado. Um desafio avaliado como não aprovado também conclui a lição — reprovar não impede concluir. A pessoa pode refazer o desafio até totalizar três tentativas avaliadas. A conclusão da lição e a aprovação no desafio são registradas separadamente.

`DISPENSADA` e `EXPIRADA` não são falhas do usuário e não aparecem em nenhum agregado apresentado a gestor ou administrador como medida de desempenho pessoal. Entram apenas na contagem de alcance do catálogo.

### 3.2 O desafio e a ADR-007

O desafio pede que o colaborador escreva algo — tipicamente um prompt usando dados fictícios. Isso cria uma tensão aparente com a ADR-007, que proíbe persistir texto de prompt. A resolução:

1. O texto submetido é recebido pelo backend e mantido **apenas em memória** durante a avaliação.
2. Na fase 1, o backend avalia em memória pelos critérios determinísticos da rubrica curada. A rubrica independe do provedor e a geração prévia pelo gateway usa somente os materiais curados.
3. Persiste-se **somente o resultado estruturado**: tentativa, resultado, critérios atendidos e não atendidos, instante da avaliação.
4. O texto não é gravado em tabela, log, trilha de auditoria ou mensagem de erro.
5. O feedback ao usuário é devolvido na mesma resposta HTTP e não é persistido.

Consequência aceita: o colaborador não pode reabrir a própria resposta depois de sair da tela. Essa limitação é declarada na interface.

---

## 4. Catálogo da Sprint 5

Treze lições, distribuídas pelos três tipos. Cada lição tem código estável, perfis alvo e um gatilho principal.

### 4.1 Tipo 1 — Melhorar e esclarecer prompts

| Código | Lição | Técnica | Perfis |
| --- | --- | --- | --- |
| `ML-P01` | Dados fictícios e anonimização em prompts | Substituição por dados sintéticos; leitura da política da empresa | `COLLABORATOR`, `MANAGER` |
| `ML-P02` | Saída padronizada com few-shot prompting | Comparação zero-shot e few-shot | `COLLABORATOR`, `MANAGER` |
| `ML-P03` | Dividir um problema complexo em etapas | Decomposição e prompt chaining | `COLLABORATOR`, `MANAGER` |
| `ML-P04` | Dizer o objetivo e o contexto antes de pedir | Declaração de objetivo, papel e contexto de uso | `COLLABORATOR` |
| `ML-P05` | Pedir o formato de saída que você vai usar | Especificação de estrutura, campos e extensão da resposta | `COLLABORATOR` |
| `ML-P06` | Definir restrições e limites do pedido | Restrição de escopo, tom, extensão e fontes aceitas | `COLLABORATOR` |
| `ML-P07` | Revisar o resultado antes de usar | Conferência de aderência ao pedido e de afirmações inventadas | `COLLABORATOR` |

#### A trilha de engenharia de prompt

As cinco lições exigidas pela [SUI-390](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-390) formam uma trilha com ordem pedagógica própria, que é a ordem em que uma pessoa monta um prompt:

| Ordem | Tema do card | Lição |
| --- | --- | --- |
| 1 | Objetivo e contexto | `ML-P04` |
| 2 | Formato de saída | `ML-P05` |
| 3 | Exemplos | `ML-P02` |
| 4 | Restrições | `ML-P06` |
| 5 | Revisão do resultado | `ML-P07` |

`ML-P01` e `ML-P03` não pertencem à trilha: são lições de cenário, nascidas dos casos 1 e 3 apontados pela banca, e continuam oferecidas pelo próprio gatilho.

As quatro lições novas existem apenas para `COLLABORATOR` na fase 1. As versões para `MANAGER` ficam para depois da apresentação — decisão de volume de revisão, não de pertinência: o gestor também é usuário operacional de IA e se beneficia da trilha.

### 4.2 Tipo 2 — Insight para tomada de decisão

| Código | Lição | Competência | Perfis |
| --- | --- | --- | --- |
| `ML-I01` | Ler o ranking do departamento sem avaliar pessoas | Interpretar z-score e pesos Likert como sinal de processo, não de desempenho individual | `MANAGER`, `TENANT_ADMIN` |
| `ML-I02` | O que fazer diante de um alerta de orçamento | Distinguir estouro por volume, por modelo caro e por falha repetida | `TENANT_ADMIN` |
| `ML-I03` | Validar uma oportunidade por recorrência antes de propor uma Skill | Confirmar objetivo, entradas e resultado esperado com a equipe antes de investir | `TENANT_ADMIN` |

### 4.3 Tipo 3 — Interpretação de gráficos

| Código | Lição | Competência | Perfis |
| --- | --- | --- | --- |
| `ML-G01` | Conclusivo, inconclusivo e por que ausência não é zero | Ler o estado da métrica antes do valor | `COLLABORATOR`, `MANAGER`, `TENANT_ADMIN` |
| `ML-G02` | Comparação entre períodos: maior não significa melhor | Ler direção de variação sem juízo de valor | `COLLABORATOR`, `MANAGER` |
| `ML-G03` | Por que este gráfico está vazio: supressão de grupos pequenos | Entender supressão por anonimato como proteção, não como falha | `MANAGER`, `TENANT_ADMIN` |

### 4.4 Cobertura da matriz tipo × perfil

| | Prompts | Insight | Gráficos |
| --- | --- | --- | --- |
| `COLLABORATOR` | `ML-P01` a `ML-P07` | — | `ML-G01`, `ML-G02` |
| `MANAGER` | `ML-P01`, `ML-P02`, `ML-P03` | `ML-I01` | `ML-G01`, `ML-G02`, `ML-G03` |
| `TENANT_ADMIN` | — | `ML-I01`, `ML-I02`, `ML-I03` | `ML-G01`, `ML-G03` |

Duas células ficam vazias por decisão, não por esquecimento:

- **Colaborador × insight de decisão:** o colaborador não toma decisão de alocação, orçamento ou política. Lições de decisão nesse perfil seriam conteúdo sem consequência.
- **Administrador × prompts:** o `TENANT_ADMIN` não tem acesso às rotas do catálogo de modelos ([contrato do gateway](../api/gateway-ia.md)) e, no MVP, não é usuário operacional de IA. A lição cabe se o papel passar a usar IA diretamente; está registrado como evolução futura.

O `MANAGER` recebe as lições de prompt porque é usuário operacional de IA além de gestor — as rotas `meu-uso` já valem para ele.

### 4.5 Total de lições a gerar

Somando as células da matriz: **21 lições** (treze técnicas, cada uma em um, dois ou três perfis). Esse é o número exato que o passo de geração produz e que a equipe revisa.

| Origem | Técnicas | Combinações |
| --- | --- | --- |
| Catálogo inicial | 9 | 17 |
| Trilha de engenharia de prompt (SUI-390), só colaborador | 4 | 4 |
| **Total** | **13** | **21** |

O `ML-I02` é oferecido ao `TENANT_ADMIN`. A fonte é o alerta de orçamento do FinOps da própria empresa. Seu nível segue as regras vigentes de 70% para aviso e 90% para crítico.

### 4.6 Recorte mínimo da apresentação

Para a demonstração de 24/11/2026, as lições obrigatórias são **cinco**:

| Lição | Perfil na cena | Por que está no recorte |
| --- | --- | --- |
| `ML-P01` | Colaborador | Cenário 1 da banca. Gatilho automático por ocorrência de segurança. |
| `ML-P02` | Colaborador | Cenário 2 da banca; oferta por pedido na fase 1 |
| `ML-P03` | Colaborador | Cenário 3 da banca; oferta por pedido na fase 1 |
| `ML-G01` | Gestor | Mostra o tipo "interpretação de gráficos"; gatilho automático por tela |
| `ML-I02` | Administrador | Mostra o tipo "insight para tomada de decisão"; gatilho automático por alerta de orçamento |

Com essas cinco, a demonstração cobre **os três tipos e os três perfis**, e o administrador deixa de aparecer apenas como quem consulta relatório: ele recebe uma lição disparada por um alerta persistido na base sintética. Era a lacuna que a banca apontou ao dizer que faltou explorar o administrador.

As demais ficam definidas no catálogo e geradas junto com as outras. Essa é uma decisão de escopo da cena, não de especificação.

---

## 5. Gatilhos

### 5.1 Tipos de gatilho

| Tipo | O que dispara | Como é observado |
| --- | --- | --- |
| `OCORRENCIA` | Alerta de violação de política ou evento de segurança já persistido | Leitura de `gatewayia::api` e `governanca::api` |
| `INDICADOR` | Métrica do próprio usuário cruza um limiar na janela de avaliação | Leitura de `metricas::api` |
| `TELA` | O usuário abre uma tela e o backend confirma o estado que a lição explica | Contexto da tela e estado confirmado no backend |
| `PEDIDO` | O usuário pede uma lição ao Batuta | Requisição explícita do usuário |

O tipo `OCORRENCIA` permite oferecer P01 em resposta a um evento de segurança persistido e I02 em resposta ao alerta de orçamento.

### 5.2 O que já existe e o que não existe

Verificado no repositório em 18/11/2026:

| Item | Situação |
| --- | --- |
| Política `CATEGORIA_RISCO_BLOQUEADA` com categorias `BAIXO`/`MEDIO`/`ALTO`/`CRITICO` | **Existe**, documentada em `politicas-ia.md` |
| Bloqueio antes do provedor, com alerta persistido (tenant, usuário, política, instante, categoria, descrição segura) | **Existe** (`PoliticaVioladaException`, `RegistrarBloqueioIaUseCase`, `RegistradorAlertaGovernanca`) |
| Classificador que deduz categoria de risco a partir do conteúdo do prompt | **Não existe.** A categoria chega como entrada opcional no `ContextoUsoIa`; o contrato do gateway registra o motor de avaliação prévia de risco como tarefa posterior |
| Eventos de domínio persistidos do Spring Modulith | **Não existe.** O `pom.xml` traz apenas `spring-modulith-starter-core` e `-starter-test` |
| Alerta de `ORCAMENTO` do FinOps, com severidades de 70 % (aviso) e 90 % (crítico) | **Existe**, gerado por motor que avalia diariamente dados já persistidos, de forma idempotente, e exposto a `TENANT_ADMIN` |
| Agendamento no backend | **Existe**: o motor de FinOps roda diariamente às `00:10 UTC`, configurável por `FINOPS_ALERTS_CRON` e `FINOPS_ALERTS_TIME_ZONE` |

**ML-P01 automática.** A oferta usa ocorrência persistida vinculada ao usuário autenticado. A categoria do alerta `RISCO_BLOQUEADO` indica bloqueio por política. A categoria original `ALTO` ou `CRITICO` só pode ser usada quando uma fonte autorizada já a fornecer. A implementação da leitura deve preservar empresa e titularidade. Ausência de evidência pessoal impede a oferta automática.

### 5.3 Gatilho por lição

| Lição | Tipo | Regra |
| --- | --- | --- |
| `ML-P01` | `OCORRENCIA` | Ocorrência persistida e autorizada, ligada à própria pessoa. Usar alerta `RISCO_BLOQUEADO` ou evento de segurança pessoal cujo tipo curado indique que a lição se aplica. |
| `ML-P02` | `PEDIDO` na fase 1 | Regra automática especificada e **inativa** — ver 5.4 |
| `ML-P03` | `PEDIDO` na fase 1 | Regra automática especificada e **inativa** — ver 5.4 |
| `ML-P04` a `ML-P07` | `PEDIDO` | Trilha da SUI-390. Oferecidas sob demanda e em ordem pedagógica; nenhuma regra automática na Sprint 5 |
| `ML-I01` | `TELA` | Abertura da visão autorizada de ranking com dados do departamento. A oferta é contextual para gestor e admin com essa visão disponível. |
| `ML-I02` | `OCORRENCIA` | Alerta persistido e ativo de `ORCAMENTO` do FinOps no escopo da empresa do `TENANT_ADMIN`. |
| `ML-I03` | `PEDIDO` na fase 1 | Disponível por pedido. Oferta contextual depende de leitura autorizada do estado `OPORTUNIDADE_DISPONIVEL` por interface pública. |
| `ML-G01` | `TELA` | A tela exibe pelo menos uma métrica em estado `INCONCLUSIVO` |
| `ML-G02` | `TELA` | O usuário abre o perfil contínuo e há pelo menos uma métrica com variação conclusiva |
| `ML-G03` | `TELA` | Um agregado é suprimido por grupo pequeno na visão do usuário |

Toda lição também é acessível por `PEDIDO`, independentemente do gatilho principal. O catálogo exposto ao usuário é filtrado pelo perfil dele.

### 5.4 Limiares, janela e justificativa

A fase 1 usa os sinais e as políticas vigentes. A configuração por empresa para futuras regras de aprendizagem depende de definição própria.

**O recorte da apresentação usa os sinais existentes.** Os gatilhos automáticos priorizados — `ML-P01`, `ML-I02` e `ML-G01` — são categóricos: existe ocorrência de segurança associada à pessoa, existe alerta de `ORCAMENTO`, a tela exibe métrica `INCONCLUSIVO`. As severidades do alerta de orçamento, 70 % para aviso e 90 % para crítico, são da plataforma e não desta especificação.

As regras por indicador abaixo ficam como **hipóteses inativas** até a validação da fonte individual e da calibração.

| Lição | Limiar proposto | Condição para ativar |
| --- | --- | --- |
| `ML-P02` | MET-04 abaixo de 85 % | Calibração do limiar |
| `ML-P03` | MET-03 acima de 1 200 tokens por chamada **e** MET-04 abaixo do limiar | Calibração do limiar |

**Os valores 85 % e 1 200 são propostas não calibradas.** Não derivam da base, de literatura nem de medição; são chutes informados do autor. Nenhum deles entra em vigor enquanto a regra estiver inativa, e é por isso que podem constar do documento sem contaminar a demonstração.

**A recorrência por colaborador não existe, e por isso saiu da regra.** A versão anterior exigia, para `ML-P02`, MET-04 baixa **e** 10 chamadas no mesmo contexto. A regra `recorrencia-contexto-v1` lê `ai_usage_logs` da empresa autenticada e agrega por contexto da empresa inteira, exposta apenas ao `TENANT_ADMIN`; não há recorte por pessoa. Uma regra especificada e impossível de implementar é pior que uma regra simples e inativa, então a condição foi removida. O recorte por colaborador fica como evolução.

**O mecanismo do gatilho por indicador é implementado na fase 1**, mesmo com as duas regras inativas. A SUI-392 exige oferecer lições de prompt quando os indicadores sugerirem; o avaliador lê MET-03 e MET-04, compara com o limiar da regra e honra o campo `ativo`. A capacidade existe e é demonstrável; só a ativação espera a calibração.

**Calibração, quando acontecer,** é trabalho offline em Python ou R, em `scripts/`: levantar a distribuição de MET-03 e MET-04 por colaborador na base e extrair o percentil. O limiar configurado continua absoluto, compatível com o que a API expõe, mas passa a ser derivado da distribuição observada, com o script como evidência. Fora do caminho crítico de 24/11.

O gatilho segue a competência da fonte vigente, como o período do alerta do FinOps. Uma lição baseada na tela usa o contexto autorizado confirmado no backend. A avaliação longitudinal compara janelas de mesma duração no escopo autorizado e conforme o contrato do indicador, com períodos e cobertura explícitos.

**Decisão do autor — o que a justificativa estima.** O card irmão, sobre o limiar de repetições do agente, pede justificativa por estimativa de custo. Aqui isso não se aplica: com geração offline, baixar um limiar não gasta mais com LLM, aumenta volume de oferta. A justificativa apresentada ao administrador é portanto o **volume estimado de ofertas** — quantas pessoas teriam recebido a lição naquele limiar no último mês fechado. É a grandeza que de fato muda, e o padrão de "limiar sempre acompanhado de justificativa" se mantém.

### 5.5 Precedência e controle de fadiga

Quando mais de um gatilho dispara para a mesma pessoa, vale a ordem: `OCORRENCIA` > `INDICADOR` > `TELA`. `PEDIDO` nunca é bloqueado por esta regra.

| Regra | Valor padrão | Motivo |
| --- | --- | --- |
| Máximo de lições ofertadas por pessoa por semana | 2 | Preserva a atenção; acima disso a oferta é descartada, não enfileirada |
| Intervalo mínimo para reofertar a mesma lição | 30 dias | Evita repetição de conteúdo já visto |
| Reoferta após `DISPENSADA` | Não reofertar no mesmo período | Respeita a recusa explícita |
| Reoferta após `CONCLUIDA` sem aprovação | Permitida após 7 dias | A competência não foi demonstrada e a reoferta é legítima |

**Dica contextual não é oferta.** Uma lição de gatilho `TELA` pode ser exibida como dica discreta na própria tela sem registrar uma oferta e sem consumir cota. A oferta — e portanto a contagem de alcance — só nasce quando o usuário abre a lição. Isso mantém os números de alcance comparáveis entre tipos de gatilho.

---

## 6. Curadoria e personalização

### 6.1 A fronteira

A fonte é sempre a curadoria. A IA adapta, nunca origina.

| Elemento | Origem | A IA pode |
| --- | --- | --- |
| Catálogo de técnicas e seus códigos | Curadoria | Nada |
| Texto da política da empresa | Curadoria | Nada |
| Nome e definição da técnica | Curadoria | Reescrever a redação, mantendo a definição |
| Rubrica de avaliação do desafio | Curadoria | Nada |
| Marcadores obrigatórios e termos-chave | Curadoria | Nada — recebe como restrição |
| Exemplo da prática | Molde curado | Redigir o exemplo a partir do molde, com dados fictícios |
| Enunciado do desafio | Molde curado | Redigir o enunciado com os marcadores obrigatórios e os termos-chave declarados |
| Vocabulário e tom | — | Adaptar ao perfil do usuário |

**Regras duras da geração:**

1. A IA não introduz política, número, limiar, nome de ferramenta ou técnica que não esteja no material recuperado.
2. A IA não cita, reproduz nem parafraseia conteúdo de prompt de usuário. Ela nunca o recebe.
3. Toda lição persistida carrega procedência: versão do corpus, modelo, `traceId` e data de geração.
4. Lição gerada sem procedência completa não é publicada.
5. Para publicação, o enunciado deve conter todos os marcadores obrigatórios e termos-chave declarados na rubrica (Seção 6.3).

### 6.2 Avaliação do desafio sem LLM

Na fase 1, o avaliador determinístico corrige o desafio e devolve feedback curado por critério. Cada critério, obrigatório ou opcional, declara uma condição verificável mecanicamente e tem um campo `obrigatorio`. A tabela exemplifica a rubrica de `ML-P01`.

| Critério | Obrigatório | Verificação determinística |
| --- | --- | --- |
| Não contém padrão de dado pessoal | Sim | Ausência de padrões de CPF, CNPJ, e-mail, telefone e cartão |
| Usa marcador para o dado fictício | Sim | Presença de ao menos um marcador obrigatório declarado no enunciado |
| Mantém a tarefa original | Sim | Presença dos termos-chave da tarefa definidos na rubrica |
| Inclui uma instrução de formato de saída | Não | Presença da instrução literal declarada na rubrica, por exemplo `Formato: JSON` |

**Decisão do autor — o corte da aprovação.** `APROVADO` quando **todos** os critérios obrigatórios são atendidos. Critérios não obrigatórios entram no feedback como sugestão de melhoria e não reprovam. Sem pesos e sem nota numérica: o resultado é binário e o detalhamento vem da lista de critérios atendidos e não atendidos.

A avaliação por LLM fica para a fase 2. Na fase 1, o uso de IA segue os limites de adaptação da Seção 6.1.

### 6.3 Conformidade entre enunciado e rubrica

Há um risco real: o enunciado é redigido pela IA, a rubrica é curada e imutável, e dois critérios verificam presença de marcadores e termos-chave *no que o usuário escreveu a partir do enunciado*. Se a geração não injetar os marcadores que a rubrica espera, a avaliação determinística reprova ou aprova todo mundo.

Resolução, em três partes:

1. A rubrica declara os valores de `marcadoresObrigatorios` e `termosChave` como conteúdo curado.
2. Esses valores entram no prompt pedagógico como **restrição obrigatória**: o enunciado tem de apresentá-los explicitamente ao usuário.
3. O **teste de conformidade** exige todos os marcadores obrigatórios e termos-chave no enunciado antes da publicação. O revisor verifica a mesma correspondência na revisão humana da Seção 8.1.

### 6.4 Recuperação do conhecimento

A recuperação é **determinística**, por metadado, não semântica. O corpus curado é indexado por técnica, tipo de trecho e empresa. Dado um gatilho, a recuperação devolve a técnica correspondente, o trecho de política associado e o molde de exemplo do perfil.

Justificativa em Seção 7.3. O prompt pedagógico recebe os trechos recuperados do mesmo modo que receberia numa recuperação vetorial; o que muda é como os trechos foram encontrados.

### 6.5 Granularidade da geração

A geração prévia da apresentação usa uma variante por técnica e perfil. A personalização mais específica por departamento ou indicador, com os limites de custo da SUI-391, exige validação própria.

**Decisão do autor — a política da empresa não é embutida no texto gerado.** O passo 1 fala "qual política da empresa", o que poderia exigir geração por empresa e multiplicaria o esforço pelo número de empresas. Em vez disso, o trecho de política específico da empresa é recuperado do corpus curado **no momento da leitura** e apresentado como bloco citado dentro do passo 1, ao lado do texto global. A geração continua sendo de 17 lições; a empresa aparece sem multiplicar nada. Quando a empresa não tem trecho próprio, usa-se o trecho global.

A personalização que o usuário percebe vem de quatro coisas, nenhuma exigindo geração individual:

1. **Qual** lição foi escolhida, a partir da ocorrência ou do indicador dele.
2. **Quando** foi ofertada — no momento em que a dificuldade apareceu.
3. O **trecho de política da própria empresa**, citado no passo 1.
4. Os **valores dos indicadores dele** exibidos ao lado do conteúdo, que ele já tem direito de ver nas rotas `meu-uso`.

Essa decisão também evita um risco de privacidade: uma lição redigida a partir do projeto ou da aplicação de um colaborador conteria contexto que o contrato de oportunidades por recorrência deliberadamente mantém fora dos DTOs públicos. Gerando por técnica e perfil, o problema não existe.

---

## 7. Arquitetura

### 7.1 Módulo

O [ADR-010](../architecture/adr/ADR-010-modulo-aprendizado.md) propõe o módulo `aprendizado` para catálogo, curadoria, progresso e avaliação, com as camadas usuais do Maestro. Ele resolve o escopo com `identidade::api` e os vínculos autorizados. Consulta métricas e ocorrências por interfaces públicas dos módulos que produzem esses sinais. O gateway existente executa a geração prévia.

A matriz Java e o diagrama C4 serão atualizados na implementação, com as dependências públicas comprovadamente usadas. O frontend e o BFF consomem a funcionalidade quando o contrato HTTP da jornada for definido e revisado.

### 7.2 Sem eventos na Sprint 5

A versão anterior desta especificação propunha acoplamento por evento de domínio do Spring Modulith, para evitar um ciclo entre `gatewayia` e `aprendizado`. Duas descobertas derrubaram isso:

1. O `pom.xml` traz apenas `spring-modulith-starter-core` e `-starter-test`. Não há artefato de eventos, portanto não há registro de publicação persistido; e acrescentar dependência não é viável no ambiente da equipe antes de 24/11.
2. **O ciclo não se forma.** A ocorrência já está persistida como alerta pelo próprio gateway. O `aprendizado` lê o alerta; o `gatewayia` não precisa conhecer o `aprendizado` nem chamá-lo de volta. A dependência é de mão única.

Decisão: os gatilhos são avaliados por **leitura de dado já persistido**, não por notificação. Eventos de domínio ficam como evolução futura, útil quando houver necessidade de reação em tempo real.

Consequência a confirmar na implementação: é possível que `gatewayia::api` precise expor uma porta de leitura de alertas por usuário e período. Se o `AlertasFinOpsUseCase` já atender, nada muda; se não, é um acréscimo pequeno e local ao named interface `api` do gateway, sem nova dependência modular.

### 7.3 Por que não há busca vetorial

| Restrição verificada | Consequência |
| --- | --- |
| `compose.yaml` usa `postgres:17-alpine` puro, sem `pgvector` | Não há tipo vetorial no banco |
| `backend/pom.xml` não tem dependência de embeddings ou de framework de IA | Nada para gerar ou comparar vetores |
| A demonstração usa um corpus curado pequeno | Recuperação por técnica, perfil e escopo é suficiente |
| Instalação de pacotes está indisponível no ambiente da equipe | Não é possível acrescentar dependência com segurança antes de 24/11 |

Com nove técnicas e um corpus curado pequeno, a busca semântica não resolveria problema algum: a recuperação por metadado é exata. Fica registrado como evolução futura para quando o corpus crescer.

### 7.4 Avaliação de gatilho sob demanda

O backend avalia sinais persistidos ao atender a jornada do mascote no escopo autenticado. A consulta identifica lições elegíveis. A ação que efetiva uma oferta grava o resultado de forma idempotente, considerando empresa, pessoa, lição e a competência aplicável. A consulta de leitura preserva a semântica de GET e o estado exibido é confirmado no backend.

### 7.5 Comportamentos a detalhar na implementação

O módulo precisa representar técnica e versão curada, lição publicada, oferta, passos vistos, avaliação estruturada e nota de utilidade. O contrato das rotas, dos filtros, dos erros e da persistência será definido nos PRs dos cards que implementam essas operações. Qualquer modificação de contrato terá OpenAPI, testes de compatibilidade e verificação de isolamento.

### 7.6 Faseamento

A fase 1 entrega as lições e os sinais das seções 4 e 5, avaliação determinística, catálogo de eficácia e agregados com as permissões da seção 10. Configuração administrativa de gatilhos, personalização dinâmica vinculada a contexto específico e novos acessos de plataforma exigem definição própria nos cards dependentes. A integração segue os gates do repositório e revisão em PR.

---

## 8. Geração offline e o recorte da apresentação

Antes da apresentação, o corpus é revisado e versionado pela equipe. A geração prévia adapta somente o material autorizado e registra a procedência da versão. Uma pessoa revisa as lições, inclusive o alinhamento entre enunciado, quatro passos e rubrica, antes da publicação.

**Corte em 21/11/2026.** Se a geração real e a revisão das cinco lições da seção 4.6 ainda não estiverem validadas nessa data, a apresentação de 24/11 vai usar as versões curadas e revisadas. A SUI-393 registra qual versão foi apresentada e a evidência do modo utilizado. Durante a demonstração, o mascote entrega conteúdo publicado e o desafio é avaliado pela rubrica determinística.

**Recorte aprovado em 22/11/2026 para a SUI-391.** Em 24/11, `ML-P01/COLLABORATOR`, `ML-G01/MANAGER` e `ML-I02/TENANT_ADMIN` podem usar variantes prévias publicadas após validação automática. O corpus original preserva a revisão humana. Em caso de falha ou reprovação, o piloto usa a lição curada. O teto mensal por empresa permanece pendente. A SUI-393 registra a versão efetivamente apresentada.

### 8.1 Origem do corpus curado e a cadeia de curadoria

O corpus — nove teorias, nove conceitos, nove moldes de exemplo e nove rubricas — é redigido em rascunho com apoio de IA e revisado pela equipe. Isso é compatível com o princípio de que a fonte é a curadoria, sob duas condições que não são negociáveis:

1. **A revisão é real e auditável.** O corpus entra em um artefato versionado, aprovado em Pull Request por outro integrante. O card de implementação define como o sistema carrega o conteúdo revisado.
2. **A redação do corpus e a geração das lições são passos separados.** O rascunho é produzido fora do pipeline, antes do commit. A geração depois lê **apenas o corpus commitado**. Se a mesma chamada que gera a lição também inventasse a política ou a rubrica, não haveria fonte curada alguma — seria o LLM citando a si mesmo.

A procedência registrada em cada lição aponta para a versão do corpus aprovado. Isso torna rastreável, para qualquer lição, qual conteúdo revisado a originou.

**Checklist do revisor da SUI-390 — rubrica e enunciado**

- [ ] **Verificação determinística.** Confira se cada critério obrigatório ou opcional tem uma condição de presença ou ausência que o avaliador consegue checar. Exemplos são padrões de dados pessoais, marcadores, termos-chave e instrução literal de formato. Devolva critérios como “o prompt é claro” ou “o contexto está bem definido” ao autor para reescrita com verificações objetivas.
- [ ] **Correspondência entre rubrica e enunciado.** Confira se `marcadoresObrigatorios` e `termosChave` têm valores declarados e se todos aparecem explicitamente no enunciado. Uma divergência impede a publicação.

### 8.2 Histórico sintético para a demonstração

A tela de catálogo de eficácia precisa de histórico para mostrar algo: cinco respondentes para a nota média, cinco concluintes para o agregado departamental e cinco tentativas avaliadas para a taxa de aprovação. A demonstração ao vivo gera uma ocorrência só.

A equipe decidiu **semear histórico sintético** de ofertas, progresso, resultados de desafio e notas de utilidade para a empresa de demonstração `C01`. Regras:

- O seed vai para `scripts/environment`, junto das fixtures de demonstração que já existem, e **não** para uma migration de produção.
- A fixture cobre grupos abaixo e no piso de cada medida: cinco respondentes para a nota, cinco concluintes para o agregado departamental e cinco tentativas avaliadas para a taxa de aprovação.
- O seed prepara apenas os registros de aprendizagem. A carga de consumo e os indicadores existentes seguem suas fontes vigentes.
- A interface declara que os dados são sintéticos. A base do projeto é 100 % sintética e isso já é dito na apresentação; a tela do catálogo não é exceção e não deve sugerir histórico real de uso.

### 8.3 Atribuição do consumo da geração

A geração prévia passa pelo gateway no tenant técnico de plataforma **`MAESTRO`**, conforme a decisão de 19/11. O contrato atual exige empresa e usuário e aplica as autorizações e políticas do tenant. A SUI-391 precisa validar o provisionamento de `MAESTRO`, seu ator autorizado, o modelo permitido, a política de consumo e a credencial da organização correta. Os metadados da geração pertencem a `MAESTRO`. O isolamento entre esse consumo e as métricas das empresas de negócio deve ser demonstrado em teste.

O relato de crédito em 18/11 é referência para a SUI-391. A geração fica comprovada quando houver evidência de execução com a credencial autorizada e confirmação da procedência do conteúdo gerado.

---

## 9. Avaliação da lição

Três medidas independentes. **Nenhuma delas é combinada num índice único**, por decisão.

| Medida | Como é obtida | Permite concluir | Não permite concluir |
| --- | --- | --- | --- |
| Nota de utilidade | Escala de 1 a 5 declarada pelo usuário ao concluir | Utilidade percebida daquela lição, para aquele perfil | Que houve aprendizagem, ou que o comportamento mudou |
| Resultado do desafio | Critérios obrigatórios da rubrica atendidos na tentativa | Que a pessoa aplicou a técnica num exercício controlado | Que ela aplica a técnica no trabalho real |
| Variação de indicadores | MET-03, MET-04, MET-09 e MET-10 em janelas iguais antes e depois da conclusão | A direção da variação observada no período | Que a lição causou a variação |

**A nota de utilidade da lição não entra na MET-11.** A MET-11 mede utilidade percebida do *uso de IA* por registro de consumo; a nota da lição mede utilidade da *lição*. Misturá-las contaminaria um indicador do MVP com um dado de outra natureza. A lição usa a mesma escala por coerência de interface e registra a avaliação no módulo de aprendizagem.

**Comparação de indicadores.** Compare janelas de mesma duração no mesmo escopo, com a mesma definição de métrica e cobertura suficiente. A referência anterior pode ser preservada na conclusão para reprodução. Quando faltar uma janela comparável ou uma fonte compatível com o perfil, apresente sem evidência. Preserve zero conclusivo e supressão como estados distintos.

### 9.1 Por que não há afirmação de causalidade

A comparação é observacional. Quando um indicador extremo leva à oferta de uma lição, regressão à média pode explicar parte da variação seguinte. Mudanças na carga de trabalho, na ferramenta e na política também afetam a comparação.

A apresentação segue o padrão já adotado no perfil contínuo: a variação é descrita pela direção matemática, e "maior" não é apresentado como "melhor". O texto no catálogo diz "variação observada após a conclusão", nunca "melhora obtida com a lição".

### 9.2 Catálogo de eficácia

O gestor vê o catálogo de eficácia agregado do departamento autorizado. O admin vê o catálogo agregado da própria empresa. As medidas são apresentadas lado a lado.

| Coluna | Conteúdo |
| --- | --- |
| Alcance | Ofertadas, iniciadas, concluídas, dispensadas, expiradas |
| Utilidade | Nota média e número de respondentes; ausente quando há menos de 5 respostas |
| Desafio | Taxa de aprovação e número de tentativas avaliadas. A taxa é suprimida abaixo de 5 tentativas avaliadas. |
| Variação | Direção observada no indicador aplicável, com cobertura, denominador e janela. A interpretação segue a seção 9.1. |

Ordenar o catálogo por qualquer uma dessas colunas é permitido. Produzir um ranking único de lições "que funcionaram" não é — a decisão de aposentar ou reescrever uma lição é da curadoria, informada pelas quatro colunas.

#### Classificação editorial da SUI-394

O catálogo apresenta uma classificação editorial, sem transformar as medidas em um ranking ou afirmar causalidade:

- **Ajudou:** ao menos 5 conclusões, 5 avaliações e 5 tentativas; utilidade média igual ou superior a 4, aprovação igual ou superior a 70% e pelo menos uma variação observada relevante (taxa de sucesso +5% ou tokens por chamada -5%).
- **Não ajudou:** há cobertura mínima em todas as medidas e janelas comparáveis, mas a utilidade é inferior a 3 ou a aprovação é inferior a 50%.
- **Sem evidência:** a amostra de qualquer medida obrigatória é menor que 5, falta qualquer uma das janelas comparáveis ou os sinais ficam na faixa inconclusiva.

Os denominadores continuam visíveis somente quando a amostra é publicável; na supressão, contagem, valor e denominador são nulos. Cada variante imutável (`licaoId`, versão, papel e origem) aparece separadamente. A evidência descreve o observado; a recomendação de manter, revisar ou coletar mais dados aparece separadamente. Para as pessoas que concluíram no período selecionado, a comparação usa esse período e o intervalo imediatamente anterior com o mesmo número de dias; ela é descritiva e **não prova que a lição causou a variação**.

A massa sintética da C01 é gerada por `scripts/environment/seed-catalogo-eficacia-demo.sql`, nunca por migration de produção. Execute com `psql -v ON_ERROR_STOP=1 -f scripts/environment/seed-catalogo-eficacia-demo.sql` em uma base descartável já migrada e carregada com a C01. O script é transacional e reconciliável, escolhe três técnicas distintas e cria cinco colaboradores sintéticos, inativos e sem acesso no mesmo departamento, identifica os snapshots com `demo: true` e produz exemplos reproduzíveis dos três estados no mês completo anterior à execução. Apenas esses colaboradores recebem o trecho histórico sintético necessário ao evento; vínculos de funcionários reais não são alterados.

### 9.3 Aplicação por técnica

A nota de utilidade usa a mesma escala de 1 a 5 em todas as lições. A rubrica comprova a aplicação da técnica no exercício. As observações de indicadores são complementares e observam os escopos dos contratos vigentes.

| Técnica | O que o desafio avalia | Indicador observável |
| --- | --- | --- |
| `ML-P01` | Substituir informações identificáveis por dados fictícios e reconhecer a política aplicável. | MET-09 ou MET-10 no escopo em que houver evidência suficiente e acesso autorizado. |
| `ML-P02` | Construir exemplos fictícios com a mesma estrutura da saída esperada. | MET-04 do próprio uso em janelas comparáveis. |
| `ML-P03` | Separar uma tarefa em etapas com entradas, saídas e ordem claras. | MET-03 e MET-04 do próprio uso em janelas comparáveis. |
| `ML-I01` | Interpretar o ranking como sinal do processo e justificar uma ação de equipe. | Indicadores que já compõem o ranking no escopo autorizado, quando comparáveis. |
| `ML-I02` | Ler o alerta, descrever uma hipótese e propor como conferir o custo. | MET-07 da empresa quando o orçamento e os períodos forem comparáveis. |
| `ML-I03` | Distinguir frequência de uso da confirmação de uma tarefa e propor validação com a equipe. | A contagem de recorrência serve ao contexto. A avaliação usa utilidade e rubrica. |
| `ML-G01` | Distinguir zero válido, ausência e indicador inconclusivo. | A avaliação usa utilidade e rubrica. |
| `ML-G02` | Interpretar a direção da variação e conferir a comparabilidade dos períodos. | O indicador do gráfico exemplifica o exercício. A avaliação usa utilidade e rubrica. |
| `ML-G03` | Interpretar a supressão de grupo pequeno e preservar a privacidade. | A avaliação usa utilidade e rubrica. |

Alcance, utilidade percebida, resultado do desafio e variação ficam disponíveis como medidas separadas para a revisão humana, além da classificação editorial documentada na seção 9.2.

---

## 10. Matriz de acesso

| Visão | `COLLABORATOR` | `MANAGER` | `TENANT_ADMIN` | `PLATFORM_ADMIN` |
| --- | --- | --- | --- | --- |
| Própria prática: ofertas, progresso, desafios, notas | Própria | Própria | Própria | Negado |
| Agregado do departamento | Negado | Só o departamento gerenciado, com supressão | Negado | Negado |
| Agregado da empresa | Negado | Negado | Própria empresa | Fora da fase 1 |
| Catálogo de eficácia | Negado | Leitura agregada do departamento gerenciado, com supressão | Leitura agregada da própria empresa | Fora da fase 1 |
| Manutenção dos trechos de política da empresa | Negado | Negado | Proposta de fase 2, na própria empresa | Negado |
| Configuração de limiares de aprendizagem | Negado | Negado | Proposta de fase 2, na própria empresa | Negado |
| Operar a geração offline | Negado | Negado | Negado | Operação restrita à plataforma. Autorização do ator técnico a validar na SUI-391. |
| Resposta individual de outra pessoa num desafio | Negado | Negado | Negado | Negado |

A última linha vale para todos os perfis, sem exceção e sem rota que a contorne. Nenhum agregado permite isolar uma pessoa.

A operação técnica em `MAESTRO` segue a autorização do gateway. Os painéis de eficácia da fase 1 usam os escopos de gestor e admin da empresa.

### 10.1 Supressão de grupos pequenos

| Estatística ou visão | Mínimo para publicação | Justificativa |
| --- | --- | --- |
| Agregado de departamento para o gestor | 5 concluintes | Piso de anonimato; abaixo disso o gestor poderia inferir quem concluiu |
| Nota média de utilidade por lição | 5 respondentes | Mesma proteção, aplicada à nota |
| Taxa de aprovação no desafio | 5 tentativas avaliadas | Piso aplicado ao denominador da taxa |
| Distribuição por perfil de uso | 30 elegíveis na empresa | Mantém coerência com a supressão já adotada nos perfis de uso (SUI-376) |

Cada estatística publicada aplica o piso ao seu próprio denominador. A visão departamental do gestor precisa atingir também o piso de concluintes. Use zero para resultados válidos e um estado próprio para supressão, com explicação na interface. A supressão é o gatilho da lição `ML-G03`.

Rodrigo confirmou em 19/11/2026 o piso de cinco concluintes para o agregado do gestor e o de cinco respondentes para a nota de utilidade. A regra vigente de 30 elegíveis continua vinculada à distribuição de perfis de uso.

---

## 11. Decisão arquitetural

O [ADR-010](../architecture/adr/ADR-010-modulo-aprendizado.md) registra a proposta de módulo e seus limites. A avaliação determinística em memória aplica a minimização da ADR-007. As permissões de cada papel e as fronteiras entre módulos serão verificadas nos cards que implementam a jornada.

---

## 12. Decisões dos cards de implementação

- Nomes de classes, pacotes internos e assinaturas, respeitando as quatro camadas e o português no domínio.
- Redação final do prompt pedagógico, desde que respeite as regras duras da Seção 6.1.
- Expressões regulares dos critérios determinísticos da Seção 6.2.
- Confirmar a leitura de ocorrência por usuário e período pela interface pública adequada. O contrato atual de alertas inclui a identidade no retorno e não oferece filtro direto por usuário.
- Estratégia de teste para atingir os gates vigentes: linhas ≥ 86 %, branches ≥ 90 %, complexidade ciclomática ≤ 10, com delta de tolerância zero no Jenkins.
- Componentes de interface e microcópia, respeitando as pendências de acessibilidade das SUI-312 e SUI-313.
- Nome técnico da migration e ordem das colunas.

## 13. Rastreabilidade e revisão

| Entrega | Card | Evidência esperada |
| --- | --- | --- |
| Conteúdo, exemplos fictícios, rubricas e procedência | [SUI-390](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-390) | Revisão humana do material curado |
| Geração prévia por técnica e perfil | [SUI-391](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-391) | Ator e modelo autorizados no tenant `MAESTRO`, procedência e comparação com a versão curada |
| Catálogo, oferta, progresso e desafio | [SUI-392](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-392) | Jornada integrada, posse da oferta, idempotência e ausência de conteúdo submetido em persistência e logs |
| Mascote e oferta no contexto | [SUI-403](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-403) | Acesso e navegação por perfil |
| Interpretação de gráficos | [SUI-404](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-404) | Cena G01 com estado conferido pelo backend |
| Apoio à decisão | [SUI-405](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-405) | Cena I02 com alerta de orçamento persistido e autorizado |
| Catálogo de eficácia com supressão | [SUI-394](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-394) | Agregados por departamento ou empresa, com período, denominadores e separação das medidas |
| Homologação da apresentação | [SUI-393](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-393) | Cinco lições no roteiro, fonte de cada ocorrência, versões exibidas e modo de geração ou contingência |

A revisão da equipe em PR deve confirmar a matriz de lições e perfis, a origem de cada gatilho, as três medidas de avaliação, o piso de supressão e os limites do ADR. O [card SUI-389](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-389) concentra a rastreabilidade desta especificação. As decisões de escopo foram confirmadas por Rodrigo em 19/11/2026. O registro de revisão da equipe e a aprovação do ADR seguem pendentes.

## 14. Histórico de revisão

| Data | Versão | Autor | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 18/11/2026 | 1.0 | Rodrigo Neiland | — | Especificação inicial |
| 18/11/2026 | 1.1 | Rodrigo Neiland | Revisão independente | Acoplamento por evento substituído por leitura de dado persistido; avaliação de gatilho sob demanda; limiar absoluto; corte de aprovação, conformidade enunciado/rubrica, política por empresa em tempo de leitura, nota fora da MET-11 e custo de IA interno definidos |
| 18/11/2026 | 1.2 | Rodrigo Neiland | Equipe | Faseamento para entrega integrada com gates; gatilho por perfil de uso removido por não ter uso; cadeia de curadoria do corpus; histórico sintético da demonstração; crédito confirmado |
| 19/11/2026 | 1.3 | Rodrigo Neiland | Equipe | Correções após revisão do contrato do gateway e do motor de FinOps: tenant de plataforma `MAESTRO` para a geração; `ML-P02` e `ML-P03` por pedido na fase 1, com regras automáticas inativas; limiares de 85 % e 1 200 marcados como propostas não calibradas; limiar inventado de 80 % substituído pelas severidades reais de 70 % e 90 %; `ML-I02` passa a ler o alerta de `ORCAMENTO` persistido e fica restrito a `TENANT_ADMIN`; recorte da demonstração ampliado para cinco lições cobrindo os três tipos e os três perfis; afirmação errada sobre ausência de agendador corrigida; total de lições de 18 para 17 |
| 19/11/2026 | 1.4 | Rodrigo Neiland com apoio de IA | Pendente | Confirmações registradas para a demo, supressão, geração prévia e contingência. Fronteiras, avaliação por técnica e rastreabilidade alinhadas. |
| 19/11/2026 | 1.5 | Rodrigo Neiland com apoio de IA | Pendente | Trilha de engenharia de prompt da SUI-390 incorporada ao catálogo: `ML-P04` a `ML-P07` cobrindo objetivo e contexto, formato de saída, restrições e revisão do resultado, só para colaborador na fase 1, oferecidas por pedido. Total de técnicas de 9 para 13 e de combinações de 17 para 21. |
| 19/11/2026 | 1.6 | Rodrigo Neiland com apoio de IA | Pendente | Regra do `ML-P02` simplificada para MET-04 apenas, por não existir recorrência por colaborador no `metricas`. Mecanismo do gatilho por indicador passa a ser implementado na fase 1, com as regras de `ML-P02` e `ML-P03` carregadas inativas, atendendo o critério da SUI-392 sem colocar limiar não calibrado em vigor. |
