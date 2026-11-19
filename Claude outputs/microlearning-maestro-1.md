# Microlearning do Maestro — especificação funcional e técnica

> **Task:** SUI-389 (Sprint 5)
> **Versão:** 1.3
> **Status:** Aprovado pelo Tech Lead — aguardando revisão da equipe
> **Data:** 18/11/2026
> **Autor:** Rodrigo Neiland (Tech Lead) com apoio de IA
> **Libera:** SUI-390, SUI-391, SUI-392, SUI-403, SUI-404, SUI-405
> **Referências:** SUI-312, SUI-315, SUI-375 · [ADR-006](../architecture/adr/ADR-006-integracao-provedores-ia.md) · [ADR-007](../architecture/adr/ADR-007-privacidade-dados-ia.md) · [ADR-010](../architecture/adr/ADR-010-modulo-aprendizado.md) · [Contrato do Gateway](../api/gateway-ia.md) · [Políticas e alertas](../api/politicas-ia.md) · [RBAC](../api/rbac-multi-tenant.md) · [Perfil contínuo](perfil-continuo-uso-ia.md) · [Oportunidades por recorrência](../api/oportunidades-recorrencia.md)

---

## 1. Intenção e motivação

A banca apontou, em 16/11/2026, que o Maestro ainda não aplicava engenharia de prompt e sugeriu que a plataforma ensinasse por microlearning seguindo **teoria, conceito, prática e desafio**. Apontou também a ausência de um catálogo que registre quais microlearnings funcionaram e a falta de exploração do perfil administrador.

A resposta adotada não é uma biblioteca de cursos que o colaborador navega por vontade própria. É um **tutor reativo**: uma ocorrência observada no uso de IA revela uma competência ausente, e o Maestro ensina exatamente a técnica que resolve aquela ocorrência, no momento em que ela importa.

O Maestro não corrige prompts de terceiros. O colaborador não copia um prompt de uma ferramenta externa, traz ao Maestro e devolve à ferramenta — esse ciclo é ruim de usar e foi descartado. A engenharia de prompt entra como **conteúdo de aprendizagem**, praticada dentro do próprio Maestro, com dados fictícios.

A engenharia de prompt aparece, portanto, em duas camadas distintas:

| Camada | Onde vive | Para quê |
| --- | --- | --- |
| Prompt pedagógico | Interno ao Maestro, no módulo `aprendizado` | Orientar o LLM a gerar e a avaliar a lição a partir do corpus curado |
| Técnica ensinada | Conteúdo da lição apresentado ao usuário | Desenvolver a competência que a ocorrência revelou ausente |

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

**Critério de conclusão:** os quatro passos marcados como vistos **e** o desafio submetido e avaliado. Um desafio avaliado como não aprovado também conclui a lição — reprovar não impede concluir. O usuário pode repetir o desafio até três tentativas; a terceira encerra a oferta como `CONCLUIDA` com o resultado obtido.

`DISPENSADA` e `EXPIRADA` não são falhas do usuário e não aparecem em nenhum agregado apresentado a gestor ou administrador como medida de desempenho pessoal. Entram apenas na contagem de alcance do catálogo.

### 3.2 O desafio e a ADR-007

O desafio pede que o colaborador escreva algo — tipicamente um prompt usando dados fictícios. Isso cria uma tensão aparente com a ADR-007, que proíbe persistir texto de prompt. A resolução:

1. O texto submetido é recebido pelo backend e mantido **apenas em memória** durante a avaliação.
2. A avaliação acontece contra a rubrica curada da técnica. Quando houver LLM disponível, ele é consultado via `gatewayia` com `store=false`; sem LLM, a avaliação usa os critérios determinísticos da rubrica (Seção 6.2).
3. Persiste-se **somente o resultado estruturado**: tentativa, resultado, critérios atendidos e não atendidos, instante da avaliação.
4. O texto não é gravado em tabela, log, trilha de auditoria ou mensagem de erro.
5. O feedback ao usuário é devolvido na mesma resposta HTTP e não é persistido.

Consequência aceita: o colaborador não pode reabrir a própria resposta depois de sair da tela. Essa limitação é declarada na interface.

---

## 4. Catálogo da Sprint 5

Nove lições, distribuídas pelos três tipos. Cada lição tem código estável, perfis alvo e um gatilho principal.

### 4.1 Tipo 1 — Melhorar e esclarecer prompts

| Código | Lição | Técnica | Perfis |
| --- | --- | --- | --- |
| `ML-P01` | Dados fictícios e anonimização em prompts | Substituição por dados sintéticos; leitura da política da empresa | `COLLABORATOR`, `MANAGER` |
| `ML-P02` | Saída padronizada com few-shot prompting | Comparação zero-shot e few-shot | `COLLABORATOR`, `MANAGER` |
| `ML-P03` | Dividir um problema complexo em etapas | Decomposição e prompt chaining | `COLLABORATOR`, `MANAGER` |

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
| `COLLABORATOR` | `ML-P01`, `ML-P02`, `ML-P03` | — | `ML-G01`, `ML-G02` |
| `MANAGER` | `ML-P01`, `ML-P02`, `ML-P03` | `ML-I01` | `ML-G01`, `ML-G02`, `ML-G03` |
| `TENANT_ADMIN` | — | `ML-I01`, `ML-I02`, `ML-I03` | `ML-G01`, `ML-G03` |

Duas células ficam vazias por decisão, não por esquecimento:

- **Colaborador × insight de decisão:** o colaborador não toma decisão de alocação, orçamento ou política. Lições de decisão nesse perfil seriam conteúdo sem consequência.
- **Administrador × prompts:** o `TENANT_ADMIN` não tem acesso às rotas do catálogo de modelos ([contrato do gateway](../api/gateway-ia.md)) e, no MVP, não é usuário operacional de IA. A lição cabe se o papel passar a usar IA diretamente; está registrado como evolução futura.

O `MANAGER` recebe as lições de prompt porque é usuário operacional de IA além de gestor — as rotas `meu-uso` já valem para ele.

### 4.5 Total de lições a gerar

Somando as células da matriz: **17 lições** (nove técnicas, cada uma em um, dois ou três perfis). Esse é o número exato que o passo de geração produz e que a equipe revisa.

O `ML-I02` existe só para `TENANT_ADMIN` porque a API de alertas FinOps do tenant, que é a fonte do seu gatilho, exige esse papel — `PLATFORM_ADMIN`, `MANAGER` e `COLLABORATOR` não acessam essa versão do contrato. Levar a lição ao gestor exigiria amarrá-la ao contrato separado de alertas de governança, sem ganho proporcional.

### 4.6 Recorte mínimo da apresentação

Para a demonstração de 24/11/2026, as lições obrigatórias são **cinco**:

| Lição | Perfil na cena | Por que está no recorte |
| --- | --- | --- |
| `ML-P01` | Colaborador | Cenário 1 da banca; gatilho automático por ocorrência de segurança |
| `ML-P02` | Colaborador | Cenário 2 da banca; oferta por pedido na fase 1 |
| `ML-P03` | Colaborador | Cenário 3 da banca; oferta por pedido na fase 1 |
| `ML-G01` | Gestor | Mostra o tipo "interpretação de gráficos"; gatilho automático por tela |
| `ML-I02` | Administrador | Mostra o tipo "insight para tomada de decisão"; gatilho automático por alerta de orçamento |

Com essas cinco, a demonstração cobre **os três tipos e os três perfis**, e o administrador deixa de aparecer apenas como quem consulta relatório: ele recebe ensino disparado por um evento real. Era a lacuna que a banca apontou ao dizer que faltou explorar o administrador.

As demais ficam definidas no catálogo e geradas junto com as outras. Essa é uma decisão de escopo da cena, não de especificação.

---

## 5. Gatilhos

### 5.1 Tipos de gatilho

| Tipo | O que dispara | Como é observado |
| --- | --- | --- |
| `OCORRENCIA` | Alerta de violação de política ou evento de segurança já persistido | Leitura de `gatewayia::api` e `governanca::api` |
| `INDICADOR` | Métrica do próprio usuário cruza um limiar na janela de avaliação | Leitura de `metricas::api` |
| `TELA` | O usuário abre uma tela e o backend confirma o estado que a lição explica | Parâmetro de tela em `GET /ofertas`, estado confirmado no backend |
| `PEDIDO` | O usuário pede uma lição ao Batuta | Requisição explícita do usuário |

O tipo `OCORRENCIA` é um acréscimo ao que o card previa. Ele é necessário porque o Cenário 1 nasce de um evento discreto — uma chamada bloqueada por política de risco — e não do cruzamento de um limiar.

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

**Consequência para `ML-P01`:** o gatilho é o **alerta já persistido** de violação de política de categoria de risco, somado aos `security_events` da base sintética. Nenhum classificador novo entra no escopo. A narrativa do Cenário 1 se mantém: o Maestro recebeu a ocorrência porque a ocorrência foi registrada.

### 5.3 Gatilho por lição

| Lição | Tipo | Regra |
| --- | --- | --- |
| `ML-P01` | `OCORRENCIA` | Alerta de violação de política com categoria `ALTO` ou `CRITICO`, ou evento de segurança do colaborador no período |
| `ML-P02` | `PEDIDO` na fase 1 | Regra automática especificada e **inativa** — ver 5.4 |
| `ML-P03` | `PEDIDO` na fase 1 | Regra automática especificada e **inativa** — ver 5.4 |
| `ML-I01` | `TELA` | Gestor abre a tela de ranking do departamento pela primeira vez no período |
| `ML-I02` | `OCORRENCIA` | Alerta de `ORCAMENTO` ativo para a empresa no período, em qualquer severidade |
| `ML-I03` | `TELA` | A lista de oportunidades por recorrência retorna `OPORTUNIDADE_DISPONIVEL` |
| `ML-G01` | `TELA` | A tela exibe pelo menos uma métrica em estado `INCONCLUSIVO` |
| `ML-G02` | `TELA` | O usuário abre o perfil contínuo e há pelo menos uma métrica com variação conclusiva |
| `ML-G03` | `TELA` | Um agregado é suprimido por grupo pequeno na visão do usuário |

Toda lição também é acessível por `PEDIDO`, independentemente do gatilho principal. O catálogo exposto ao usuário é filtrado pelo perfil dele.

### 5.4 Limiares, janela e justificativa

Nenhum limiar é constante no código. Cada regra tem valor padrão da plataforma e aceita sobrescrita por empresa, pelo `TENANT_ADMIN`.

**Os gatilhos da fase 1 não usam limiar nenhum.** Os três automáticos — `ML-P01`, `ML-I02` e `ML-G01` — são categóricos: existe alerta de risco `ALTO`/`CRITICO`, existe alerta de `ORCAMENTO`, a tela exibe métrica `INCONCLUSIVO`. As severidades do alerta de orçamento, 70 % para aviso e 90 % para crítico, são da plataforma e não desta especificação.

As regras por indicador abaixo ficam **especificadas e inativas** (`ativo = false` no seed):

| Lição | Limiar proposto | Condição para ativar |
| --- | --- | --- |
| `ML-P02` | MET-04 abaixo de 85 % **e** 10 chamadas no mesmo contexto | Calibração do limiar **e** consulta de recorrência por colaborador no `metricas` |
| `ML-P03` | MET-03 acima de 1 200 tokens por chamada **e** MET-04 abaixo do limiar | Calibração do limiar |

**Os valores 85 % e 1 200 são propostas não calibradas.** Não derivam da base, de literatura nem de medição; são chutes informados do autor. Nenhum deles entra em vigor enquanto a regra estiver inativa, e é por isso que podem constar do documento sem contaminar a demonstração.

**A recorrência por colaborador não existe.** A regra `recorrencia-contexto-v1` lê `ai_usage_logs` da empresa autenticada e agrega por contexto da empresa inteira, exposta apenas ao `TENANT_ADMIN`. Um recorte por pessoa é consulta nova no módulo `metricas` e está fora da fase 1.

**Calibração, quando acontecer,** é trabalho offline em Python ou R, em `scripts/`: levantar a distribuição de MET-03 e MET-04 por colaborador na base e extrair o percentil. O limiar configurado continua absoluto, compatível com o que a API expõe, mas passa a ser derivado da distribuição observada, com o script como evidência. Fora do caminho crítico de 24/11.

**"Período" e "janela de avaliação" significam, em todo este documento, o mês calendário em curso**, com início inclusivo e fim exclusivo calculados em UTC — a mesma convenção das demais métricas e da regra de recorrência. Os períodos `BIMONTHLY`, `QUARTERLY` e `SEMESTERLY` dos dashboards não participam de nenhum gatilho; o estado de um gatilho nunca depende de filtro escolhido no cliente.

**Decisão do autor — o que a justificativa estima.** O card irmão, sobre o limiar de repetições do agente, pede justificativa por estimativa de custo. Aqui isso não se aplica: com geração offline, baixar um limiar não gasta mais com LLM, aumenta volume de oferta. A justificativa apresentada ao administrador é portanto o **volume estimado de ofertas** — quantas pessoas teriam recebido a lição naquele limiar no último mês fechado. É a grandeza que de fato muda, e o padrão de "limiar sempre acompanhado de justificativa" se mantém.

### 5.5 Precedência e controle de fadiga

Quando mais de um gatilho dispara para a mesma pessoa, vale a ordem: `OCORRENCIA` > `INDICADOR` > `TELA`. `PEDIDO` nunca é bloqueado por esta regra.

| Regra | Valor padrão | Motivo |
| --- | --- | --- |
| Máximo de lições ofertadas por pessoa por semana | 2 | Preserva a atenção; acima disso a oferta é descartada, não enfileirada |
| Intervalo mínimo para reofertar a mesma lição | 30 dias | Evita repetição de conteúdo já visto |
| Reoferta após `DISPENSADA` | Não reofertar no mesmo período | Respeita a recusa explícita |
| Reoferta após `CONCLUIDA` sem aprovação | Permitida após 7 dias | A competência não foi demonstrada e a reoferta é legítima |

**Dica contextual não é oferta.** Uma lição de gatilho `TELA` pode ser exibida como dica discreta na própria tela sem criar linha em `learning_offers` e sem consumir cota. A oferta — e portanto a contagem de alcance — só nasce quando o usuário abre a lição. Isso mantém os números de alcance comparáveis entre tipos de gatilho.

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
| Enunciado do desafio | Molde curado | Redigir o enunciado, incluindo os marcadores obrigatórios |
| Vocabulário e tom | — | Adaptar ao perfil do usuário |

**Regras duras da geração:**

1. A IA não introduz política, número, limiar, nome de ferramenta ou técnica que não esteja no material recuperado.
2. A IA não cita, reproduz nem parafraseia conteúdo de prompt de usuário. Ela nunca o recebe.
3. Toda lição persistida carrega procedência: versão do corpus, modelo, `traceId` e data de geração.
4. Lição gerada sem procedência completa não é publicada.
5. Lição cujo enunciado não contenha todos os marcadores obrigatórios da rubrica não é publicada (Seção 6.3).

### 6.2 Avaliação do desafio sem LLM

A rubrica curada é escrita de forma que permita avaliação determinística, e não apenas por LLM. Cada critério é verificável por regra e tem um campo `obrigatorio`. Exemplo para `ML-P01`:

| Critério | Obrigatório | Verificação determinística |
| --- | --- | --- |
| Não contém padrão de dado pessoal | Sim | Ausência de padrões de CPF, CNPJ, e-mail, telefone e cartão |
| Usa dado claramente fictício | Sim | Presença de ao menos um marcador obrigatório declarado no enunciado |
| Mantém a tarefa original | Sim | Presença dos termos-chave da tarefa definidos na rubrica |
| Declara o papel esperado da IA | Não | Presença de instrução de papel ou de formato de saída |

**Decisão do autor — o corte da aprovação.** `APROVADO` quando **todos** os critérios obrigatórios são atendidos. Critérios não obrigatórios entram no feedback como sugestão de melhoria e não reprovam. Sem pesos e sem nota numérica: o resultado é binário e o detalhamento vem da lista de critérios atendidos e não atendidos.

Quando o LLM está disponível, ele avalia os mesmos critérios e produz o texto de feedback. Quando não está, a avaliação determinística produz o resultado e o feedback vem de textos curados por critério. **O desafio funciona em qualquer cenário de disponibilidade** — isso não é degradação graciosa opcional, é requisito.

### 6.3 Conformidade entre enunciado e rubrica

Há um risco real: o enunciado é redigido pela IA, a rubrica é curada e imutável, e dois critérios verificam presença de marcadores e termos-chave *no que o usuário escreveu a partir do enunciado*. Se a geração não injetar os marcadores que a rubrica espera, a avaliação determinística reprova ou aprova todo mundo.

Resolução, em três partes:

1. A rubrica declara `marcadoresObrigatorios` e `termosChave` como conteúdo curado.
2. Esses valores entram no prompt pedagógico como **restrição obrigatória**: o enunciado tem de apresentá-los explicitamente ao usuário.
3. Após a geração, um **teste de conformidade** verifica que o enunciado contém todos os marcadores obrigatórios. Falhar nesse teste impede a publicação, como falta de procedência. O item entra também no checklist de revisão humana.

### 6.4 Recuperação do conhecimento

A recuperação é **determinística**, por metadado, não semântica. O corpus curado é indexado por técnica, tipo de trecho e empresa. Dado um gatilho, a recuperação devolve a técnica correspondente, o trecho de política associado e o molde de exemplo do perfil.

Justificativa em Seção 7.3. O prompt pedagógico recebe os trechos recuperados do mesmo modo que receberia numa recuperação vetorial; o que muda é como os trechos foram encontrados.

### 6.5 Granularidade da geração

**A lição é gerada por par (técnica × perfil), não por pessoa e não por empresa.** Esta é a decisão que torna o conjunto finito, pré-gerável e auditável: 17 lições persistidas (Seção 4.5).

**Decisão do autor — a política da empresa não é embutida no texto gerado.** O passo 1 fala "qual política da empresa", o que poderia exigir geração por empresa e multiplicaria o esforço pelo número de empresas. Em vez disso, o trecho de política específico da empresa é recuperado de `learning_corpus_entries` **no momento da leitura** e apresentado como bloco citado dentro do passo 1, ao lado do texto global. A geração continua sendo de 17 lições; a empresa aparece sem multiplicar nada. Quando a empresa não tem trecho próprio, usa-se o trecho global.

A personalização que o usuário percebe vem de quatro coisas, nenhuma exigindo geração individual:

1. **Qual** lição foi escolhida, a partir da ocorrência ou do indicador dele.
2. **Quando** foi ofertada — no momento em que a dificuldade apareceu.
3. O **trecho de política da própria empresa**, citado no passo 1.
4. Os **valores dos indicadores dele** exibidos ao lado do conteúdo, que ele já tem direito de ver nas rotas `meu-uso`.

Essa decisão também evita um risco de privacidade: uma lição redigida a partir do projeto ou da aplicação de um colaborador conteria contexto que o contrato de oportunidades por recorrência deliberadamente mantém fora dos DTOs públicos. Gerando por técnica e perfil, o problema não existe.

---

## 7. Arquitetura

### 7.1 Módulo

Catálogo, corpus, lições, progresso e avaliação ficam num módulo novo de primeiro nível: **`aprendizado`**, com as quatro camadas padrão (`interfaces`, `application`, `domain`, `infrastructure`).

Dependências declaradas no `@ApplicationModule`:

| Depende de | Para |
| --- | --- |
| `metricas::api` | MET-03, MET-04, MET-07 e a regra de recorrência nos gatilhos por indicador |
| `governanca::api` | Eventos de segurança |
| `gatewayia::api` | Alertas de violação de política e geração pelo LLM |
| `organizacao::api` | Empresa, departamento e cargo para escopo e supressão |
| `identidade::api` | Perfil do usuário autenticado |

`dashboards` passa a depender de `aprendizado::api` para as telas dos três perfis.

Observação de conformidade: `backend-structure.md` descreve `metricas` dependendo apenas de `organizacao::api`, mas o `package-info.java` do módulo declara `organizacao::api` e `identidade::api`. A documentação está defasada e deve ser corrigida na mesma PR que atualiza a matriz.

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
| Geração de embeddings pela OpenAI depende do mesmo crédito esgotado | A indexação também ficaria bloqueada |
| Instalação de pacotes está indisponível no ambiente da equipe | Não é possível acrescentar dependência com segurança antes de 24/11 |

Com nove técnicas e um corpus curado pequeno, a busca semântica não resolveria problema algum: a recuperação por metadado é exata. Fica registrado como evolução futura para quando o corpus crescer.

### 7.4 Avaliação de gatilho sob demanda

Existe agendamento no backend — o motor de FinOps roda diariamente às `00:10 UTC` —, portanto o padrão está disponível se for preciso. Ele não é preciso aqui: a oferta só tem sentido quando a pessoa está presente, e um lote diário acrescentaria idempotência e lock sem entregar nada na fase 1. Em vez disso:

- `GET /ofertas` **avalia as regras no momento da chamada**, para o usuário autenticado e o período em curso.
- O resultado é materializado em `learning_offers`. Uma oferta já existente para o mesmo par (pessoa, lição) no período não é recriada — a chave única garante idempotência.
- A cota semanal e os intervalos de reoferta (Seção 5.5) são aplicados na mesma avaliação.
- A avaliação é barata: são leituras agregadas já suportadas pelos repositórios de `metricas` e pelos alertas do gateway, no escopo de uma pessoa e de um mês.

Lote diário fica como evolução futura, para quando a oferta precisar chegar por notificação fora da sessão.

### 7.5 Modelo de dados

Tabelas em inglês, conforme convenção da base; domínio Java em português, conforme convenção do projeto. Nova migration Flyway a partir de V38.

| Tabela | Conteúdo | Observação |
| --- | --- | --- |
| `learning_techniques` | Catálogo curado: código, tipo, título, perfis alvo, duração alvo, rubrica, versão do corpus, ativo | A rubrica vive aqui, nunca na lição gerada |
| `learning_corpus_entries` | Trechos curados: técnica, empresa (nulo para global), tipo de trecho, texto, versão | Fonte da recuperação; o trecho da empresa é lido em tempo de leitura |
| `learning_lessons` | Lição gerada: técnica, perfil, teoria, conceito, prática, enunciado do desafio, procedência | Único por (técnica, perfil); agnóstico de empresa |
| `learning_trigger_rules` | Regra: técnica, tipo de gatilho, indicador, limiar, janela, precedência, empresa (nulo para padrão) | Sobrescrita por empresa |
| `learning_offers` | Oferta: empresa, funcionário, lição, regra, instante, estado | Único por (funcionário, lição, período) |
| `learning_progress` | Passo visto: oferta, passo, instante | Quatro linhas no máximo por oferta |
| `learning_challenge_results` | Resultado: oferta, tentativa, resultado, critérios atendidos e não atendidos, instante | **Sem coluna de texto submetido** |
| `learning_feedback` | Nota de utilidade de 1 a 5: oferta, nota, instante | Escala igual à da MET-11, mas medida distinta (Seção 9) |

A rubrica em `learning_techniques` é um documento estruturado com, por critério: código, descrição, `obrigatorio`, forma de verificação determinística e texto de feedback curado; mais, no nível da técnica, `marcadoresObrigatorios` e `termosChave`.

Nenhuma tabela tem coluna de prompt, resposta, corpo de requisição ou texto livre do usuário.

### 7.6 Rotas

Backend, sob `/api/v1/empresas/{empresaId}/aprendizado`:

| Rota | Perfis | Função | Fase |
| --- | --- | --- | --- |
| `GET /ofertas?tela={tela}` | `COLLABORATOR`, `MANAGER`, `TENANT_ADMIN` | Avalia os gatilhos e devolve as ofertas ativas do usuário autenticado. `tela` é opcional e restrito a um enum de telas conhecidas | 1 |
| `GET /ofertas/{ofertaId}` | mesmos | Conteúdo dos quatro passos, com o trecho de política da empresa | 1 |
| `POST /ofertas/{ofertaId}/passos/{passo}` | mesmos | Marca passo como visto | 1 |
| `POST /ofertas/{ofertaId}/desafio` | mesmos | Submete o desafio; devolve avaliação e feedback, sem persistir o texto | 1 |
| `POST /ofertas/{ofertaId}/utilidade` | mesmos | Registra nota de 1 a 5 | 1 |
| `POST /ofertas/{ofertaId}/dispensa` | mesmos | Recusa a oferta | 1 |
| `GET /catalogo` | `TENANT_ADMIN`, `PLATFORM_ADMIN` | Catálogo com as medidas de eficácia | 1 |
| `GET /agregados` | `MANAGER`, `TENANT_ADMIN` | Agregados no escopo do perfil, com supressão | 1 |
| `POST /geracao` | `PLATFORM_ADMIN` | Dispara a geração offline das 17 lições | 1 |
| `PUT /limiares/{tecnicaCodigo}` | `TENANT_ADMIN` | Sobrescreve limiar da empresa, com o volume estimado de ofertas | 2 |
| `POST /corpus` · `PUT /corpus/{entradaId}` | `TENANT_ADMIN` | Mantém os trechos de política da própria empresa | 2 |
| `GET /agregados` para `PLATFORM_ADMIN` | `PLATFORM_ADMIN` | Agregados por empresa alvo, com auditoria do acesso | 2 |

O parâmetro `tela` informa **qual tela** o usuário abriu, não o estado dela: o backend confirma por si o estado que a lição explica (métrica `INCONCLUSIVO`, agregado suprimido, variação conclusiva). Escopo — empresa, funcionário, departamento — continua resolvido do JWT e dos vínculos persistidos, nunca do cliente. Leituras retornam `Cache-Control: no-store`.

**Entrada do corpus curado:** os trechos globais e as nove técnicas, com rubricas, entram por **migration Flyway de seed**, versionada com o código. Na fase 1, trechos específicos de empresa entram pela mesma migration; a manutenção pelo administrador vem na fase 2. Não há CRUD administrativo de técnicas — mudar uma técnica é mudar código, o que é adequado para conteúdo que precisa de revisão em PR.

### 7.7 Faseamento para entrega integrada

A equipe decidiu entregar **integrado na `main`, sob os gates vigentes** (linhas ≥ 86 %, branches ≥ 90 %, complexidade ≤ 10, delta de tolerância zero no Jenkins), e não num branch de demonstração.

**Risco registrado, uma vez:** um módulo novo com oito tabelas, nove rotas e interface de quatro passos, cumprindo esses gates em seis dias e depois do congelamento de 13/11, é agressivo. O que torna a decisão viável é cortar escopo, não comprimir testes — cobertura abaixo do gate reprova no Jenkins e não entra na `main` de jeito nenhum.

| Fase | Conteúdo | Quando |
| --- | --- | --- |
| 1 | Nove rotas, oito tabelas, os três tipos de gatilho em uso, avaliação determinística do desafio, catálogo de eficácia e agregados de departamento e empresa | Até 24/11, integrado e com gates |
| 2 | Configuração de limiar pelo administrador com volume estimado, manutenção do corpus por empresa, agregados do `PLATFORM_ADMIN` com auditoria | Depois da apresentação |

O que **não** se corta da fase 1, porque são critérios de aceite do card: a estrutura de quatro passos, o catálogo das nove lições, os gatilhos por lição, as três medidas de avaliação, a matriz de acesso e a supressão de grupos pequenos.

O que foi movido para a fase 2 é configuração e curadoria em runtime — nada disso aparece na demonstração, porque os limiares e o corpus vêm da migration de seed. A matriz de acesso da Seção 10 continua valendo integralmente como especificação; o que a fase 2 adia são três rotas de escrita e leitura, não a regra de autorização.

---

## 8. Geração offline e o recorte da apresentação

A geração pelo LLM **não roda durante a apresentação de 24/11/2026**. O caminho da demonstração é somente de leitura.

| Etapa | Quando | O que acontece |
| --- | --- | --- |
| Redação do corpus | Antes da geração | Rascunho produzido com apoio de IA, revisado pela equipe e **commitado na migration de seed** (Seção 8.1) |
| Geração | Antes de 24/11 | `POST /geracao` roda com crédito disponível; as 17 lições são geradas a partir do corpus commitado e persistidas com procedência |
| Conformidade | Antes de 24/11 | O teste da Seção 6.3 barra lição sem marcadores obrigatórios ou sem procedência |
| Revisão | Antes de 24/11 | A equipe lê cada lição publicada; conteúdo reprovado é regerado ou corrigido, e a correção é registrada |
| Demonstração | 24/11 | A ocorrência é simulada na base sintética, o gatilho dispara, a lição é lida do banco e o desafio é avaliado |

Avaliação do desafio na demonstração: pela rubrica determinística (Seção 6.2), sem chamada externa. Isso elimina a dependência de rede no momento da apresentação.

### 8.3 Atribuição do consumo da geração

O contrato do gateway não admite chamada sem dono: toda execução recebe um `ContextoUsoIa` com `tenantId` e `usuarioId`, e o metadado persiste `company_id` e `user_id` como responsáveis. Além disso, antes de qualquer chamada externa o Gateway consulta o catálogo da empresa, e só uma combinação provedor/modelo com status `AUTORIZADO` prossegue — modelo fora do catálogo é recusado antes de sair para o provedor.

Logo, "contexto técnico sem empresa" não existe. A geração precisa de um tenant real.

**Decisão: tenant de plataforma dedicado, identificado como `MAESTRO`.** A geração não é uso de IA de uma empresa cliente; é a plataforma produzindo o próprio conteúdo, e recebe um tenant próprio em vez de um tenant de negócio.

Isso resolve a contaminação sem tocar em `metricas`: toda consulta de métrica é escopada por empresa, então as chamadas de geração simplesmente não existem para a `C01` ou para qualquer outra empresa. Nenhuma query precisa de filtro de exclusão.

O que o seed precisa criar:

| Item | Por quê |
| --- | --- |
| Linha em `companies` para `MAESTRO` | `tenantId` é obrigatório no `ContextoUsoIa` |
| Usuário técnico vinculado a `MAESTRO` | `user_id` é obrigatório no metadado |
| Entrada em `authorized_ai_models`: OpenAI + `gpt-4o-mini`, status `AUTORIZADO` | Sem ela a geração é recusada antes do provedor |
| Nenhuma linha em `ai_budgets` para `MAESTRO` | Geração não consome orçamento de ninguém; MET-07 fica inconclusiva ali, o que é correto |
| Nenhuma política `LIMITE_CUSTO_ESTIMADO_USD` restritiva | A estimativa usa um token a cada quatro caracteres da entrada mais o máximo de saída; o prompt pedagógico com os trechos recuperados é grande e uma política apertada bloquearia a geração |
| `LIMITE_TOKENS_SAIDA` compatível com o `maximoTokensSaida` da geração | Mesmo motivo |

O identificador é `MAESTRO`, e não `C00`, para que num agrupamento por empresa durante a apresentação ele não seja confundido com uma das 18 empresas sintéticas.

Efeito colateral aceito: o `PLATFORM_ADMIN` passa a ver 19 empresas. A escolha é rotular em vez de esconder — "MAESTRO (plataforma)" é autoexplicativo e não exige filtro novo em lugar algum.

Alternativas rejeitadas: gerar sob a `C01`, porque as chamadas cairiam exatamente nos números da demonstração e ficariam sujeitas às políticas e ao orçamento dela; e gerar fora do gateway por script, porque contraria a ADR-006, descarta a trilha de metadados e abre mão da evidência que fecha a SUI-387.

**Crédito na OpenAI: resolvido.** As evidências da SUI-386 registram `invalid_api_key` em 11/11 e `credit_balance_exhausted` em 12/11 — o adapter funciona de ponta a ponta, mas nenhuma geração havia sido concluída. A equipe confirmou que haverá crédito antes de 24/11, então as 17 lições são geradas de verdade e a execução fica como evidência de que o conceito funciona, não apenas como especificação. A primeira geração bem-sucedida também fecha a pendência que a SUI-387 deixou aberta.

### 8.1 Origem do corpus curado e a cadeia de curadoria

O corpus — nove teorias, nove conceitos, nove moldes de exemplo e nove rubricas — é redigido em rascunho com apoio de IA e revisado pela equipe. Isso é compatível com o princípio de que a fonte é a curadoria, sob duas condições que não são negociáveis:

1. **A revisão é real e auditável.** O corpus revisado entra por migration Flyway, logo passa por Pull Request com aprovação de outro integrante, como qualquer código. O conteúdo aprovado em PR *é* o conteúdo curado; o rascunho não tem status nenhum.
2. **A redação do corpus e a geração das lições são passos separados.** O rascunho é produzido fora do pipeline, antes do commit. A geração depois lê **apenas o corpus commitado**. Se a mesma chamada que gera a lição também inventasse a política ou a rubrica, não haveria fonte curada alguma — seria o LLM citando a si mesmo.

A procedência registrada em cada lição aponta para a versão do corpus, que é a versão da migration. Isso torna rastreável, para qualquer lição, qual conteúdo revisado a originou.

### 8.2 Histórico sintético para a demonstração

A tela de catálogo de eficácia precisa de histórico para mostrar algo: cinco respondentes para a nota média, cinco concluintes para o agregado departamental, taxa de aprovação. A demonstração ao vivo gera uma ocorrência só.

A equipe decidiu **semear histórico sintético** de ofertas, progresso, resultados de desafio e notas de utilidade para a empresa de demonstração `C01`. Regras:

- O seed vai para `scripts/environment`, junto das fixtures de demonstração que já existem, e **não** para uma migration de produção.
- O volume respeita os pisos de supressão da Seção 10.1, para que a tela apareça preenchida e não suprimida.
- Os registros semeados não alteram `ai_usage_logs` nem qualquer indicador do MVP: ficam contidos nas tabelas `learning_*`.
- A interface declara que os dados são sintéticos. A base do projeto é 100 % sintética e isso já é dito na apresentação; a tela do catálogo não é exceção e não deve sugerir histórico real de uso.

---

## 9. Avaliação da lição

Três medidas independentes. **Nenhuma delas é combinada num índice único**, por decisão.

| Medida | Como é obtida | Permite concluir | Não permite concluir |
| --- | --- | --- | --- |
| Nota de utilidade | Escala de 1 a 5 declarada pelo usuário ao concluir | Utilidade percebida daquela lição, para aquele perfil | Que houve aprendizagem, ou que o comportamento mudou |
| Resultado do desafio | Critérios obrigatórios da rubrica atendidos na tentativa | Que a pessoa aplicou a técnica num exercício controlado | Que ela aplica a técnica no trabalho real |
| Variação de indicadores | MET-03, MET-04, MET-09 e MET-10 em janelas iguais antes e depois da conclusão | A direção da variação observada no período | Que a lição causou a variação |

**A nota de utilidade da lição não entra na MET-11.** A MET-11 mede utilidade percebida do *uso de IA* por registro de consumo; a nota da lição mede utilidade da *lição*. Misturá-las contaminaria um indicador do MVP com um dado de outra natureza. A escala é a mesma por coerência de interface; a persistência é separada, em `learning_feedback`.

**A variação de indicadores usa snapshot, não recálculo.** No instante da conclusão, grava-se o valor das métricas do gatilho na janela anterior; a comparação posterior usa esse valor congelado. Recalcular o passado a cada consulta produziria números que mudam sozinhos conforme a base é reprocessada.

### 9.1 Por que não há afirmação de causalidade

Não existe grupo de controle: a lição é ofertada justamente a quem cruzou um limiar, o que produz regressão à média independentemente de qualquer aprendizagem. Somam-se a isso confundidores não controlados — carga da sprint, troca de ferramenta, sazonalidade, mudança de política da empresa no mesmo período.

A apresentação segue o padrão já adotado no perfil contínuo: a variação é descrita pela direção matemática, e "maior" não é apresentado como "melhor". O texto no catálogo diz "variação observada após a conclusão", nunca "melhora obtida com a lição".

### 9.2 Catálogo de eficácia

Atende diretamente a observação da banca sobre "não ter um catálogo dos microlearnings que funcionaram". O `TENANT_ADMIN` vê, por lição, as medidas **lado a lado e separadas**:

| Coluna | Conteúdo |
| --- | --- |
| Alcance | Ofertadas, iniciadas, concluídas, dispensadas, expiradas |
| Utilidade | Nota média e número de respondentes; ausente quando há menos de 5 respostas |
| Desafio | Taxa de aprovação e número de tentativas avaliadas |
| Variação | Proporção de concluintes com variação favorável no indicador do gatilho, com a ressalva da Seção 9.1 sempre visível |

Ordenar o catálogo por qualquer uma dessas colunas é permitido. Produzir um ranking único de lições "que funcionaram" não é — a decisão de aposentar ou reescrever uma lição é da curadoria, informada pelas quatro colunas.

---

## 10. Matriz de acesso

| Visão | `COLLABORATOR` | `MANAGER` | `TENANT_ADMIN` | `PLATFORM_ADMIN` |
| --- | --- | --- | --- | --- |
| Própria prática: ofertas, progresso, desafios, notas | Própria | Própria | Própria | Negado |
| Agregado do departamento | Negado | Só o departamento gerenciado, com supressão | Negado | Negado |
| Agregado da empresa | Negado | Negado | Própria empresa | Por empresa alvo, auditado |
| Catálogo e eficácia das lições | Negado | Negado | Leitura e curadoria | Leitura |
| Trechos de política da empresa no corpus | Negado | Negado | Mantém | Negado |
| Limiares de gatilho | Negado | Negado | Configura a própria empresa | Negado |
| Disparar geração offline | Negado | Negado | Negado | Permitido |
| Resposta individual de outra pessoa num desafio | Negado | Negado | Negado | Negado |

A última linha vale para todos os perfis, sem exceção e sem rota que a contorne. Nenhum agregado permite isolar uma pessoa.

`PLATFORM_ADMIN` segue a regra vigente de não ver nomes de colaboradores nem ranking: os agregados que ele consulta são contagens por empresa, com auditoria do acesso, conforme já definido no RBAC.

### 10.1 Supressão de grupos pequenos

| Escopo | Mínimo de pessoas | Justificativa |
| --- | --- | --- |
| Agregado de departamento para o gestor | 5 concluintes | Piso de anonimato; abaixo disso o gestor poderia inferir quem concluiu |
| Nota média de utilidade por lição | 5 respondentes | Mesma proteção, aplicada à nota |
| Distribuição por perfil de uso | 30 elegíveis na empresa | Mantém coerência com a supressão já adotada nos perfis de uso (SUI-376) |

Suprimido não é zero. O agregado suprimido retorna estado próprio e a interface explica a razão — e é exatamente o gatilho da lição `ML-G03`. Valor suprimido nunca é apresentado como zero, seguindo a regra geral das métricas do projeto.

**Decidido em 19/11/2026:** piso de cinco. É o piso de anonimato mais comum, e 30 — usado no nível da empresa para distribuição de perfis — inviabilizaria qualquer agregado departamental na base sintética, onde os departamentos têm poucas dezenas de pessoas.

**O piso vale para o denominador de toda estatística publicada, não só para a contagem de conclusões.** Uma taxa de aprovação sobre três tentativas identifica pessoas tão bem quanto uma lista de nomes. Então: agregado de departamento exige cinco concluintes; nota média exige cinco respondentes; taxa de aprovação exige cinco tentativas avaliadas. Cada célula é suprimida pelo seu próprio denominador, de forma independente.

**Limitação conhecida e aceita:** o piso protege contra identificação direta, não contra diferenciação entre períodos — alguém que compare o agregado de dois meses consecutivos num departamento pequeno pode inferir mudanças individuais. Defender-se disso exigiria orçamento de privacidade com ruído, que está fora do escopo do MVP. Fica registrado como limitação, não como defeito a corrigir na Sprint 5.

---

## 11. Decisão arquitetural

Registrada em **ADR-010 — Módulo de aprendizado e leitura de ocorrências persistidas**, a ser criada a partir de `ADR-000-modelo.md`, com estes elementos:

- **Decisão principal:** catálogo, corpus, lições, progresso e avaliação no módulo `aprendizado`; gatilhos avaliados por leitura de dado já persistido; geração via `gatewayia::api`.
- **Alternativas documentadas:** acoplamento por evento de domínio do Modulith (rejeitada: artefato de eventos não instalado, dependência inviável antes de 24/11, e o ciclo que o evento evitaria não se forma); reaproveitar o módulo `creditos` (rejeitada: `package-info.java` declara "Pontos, níveis, missões, reconhecimento e regras de visibilidade" — dois domínios no mesmo módulo); dividir catálogo e geração entre `aprendizado` e `gatewayia` (rejeitada: o prompt pedagógico é regra de aprendizagem, não de gateway, e o acoplamento contraria a ADR-006).
- **Critérios de conformidade:** nenhuma tabela do módulo com coluna de prompt, resposta ou texto submetido; resposta de desafio avaliada em memória com persistência apenas do resultado estruturado; `ApplicationModules.verify()` e ArchUnit cobrindo o módulo novo; matriz de dependências permitidas atualizada em `backend-structure.md`, incluindo a correção da linha de `metricas`, com teste correspondente; geração de lição não atribuída ao orçamento de empresa.
- **Relação com C4:** atualizar o diagrama de módulos do backend com o nono módulo e as novas arestas.

A ADR-010 não substitui a ADR-007; deriva dela. **Decisão do autor:** mantive uma única ADR, tratando a avaliação em memória como critério de conformidade e não como decisão separada, porque a convenção do projeto é uma decisão principal por ADR. Se a equipe entender que a exceção aparente à ADR-007 merece registro próprio, ela se desdobra em ADR-011.

---

## 12. O que fica a critério de quem implementa

- Nomes de classes, pacotes internos e assinaturas, respeitando as quatro camadas e o português no domínio.
- Redação final do prompt pedagógico, desde que respeite as regras duras da Seção 6.1.
- Expressões regulares dos critérios determinísticos da Seção 6.2.
- Confirmar se `AlertasFinOpsUseCase` já atende à leitura de alertas por usuário e período ou se o named interface `api` do gateway precisa de um método a mais (Seção 7.2).
- Estratégia de teste para atingir os gates vigentes: linhas ≥ 86 %, branches ≥ 90 %, complexidade ciclomática ≤ 10, com delta de tolerância zero no Jenkins.
- Componentes de interface e microcópia, respeitando as pendências de acessibilidade das SUI-312 e SUI-313.
- Nome técnico da migration e ordem das colunas.

## 13. Pendências para a equipe

| # | Pendência | Responsável | Bloqueia |
| --- | --- | --- | --- |
| 1 | ~~Colocar crédito na conta OpenAI~~ — **concluído em 18/11/2026**; falta confirmar que o saldo está na mesma organização da chave de API em uso | Tech Lead | Geração das 17 lições |
| 2 | Revisar o corpus em PR — nove teorias, conceitos, moldes e rubricas | Equipe | Geração, que só lê corpus commitado |
| 3 | Revisar as 17 lições geradas antes da apresentação | Equipe | Publicação do catálogo |
| 4 | **Conferir se alguma empresa da base tem consumo de orçamento ≥ 70 % no período da demonstração.** Se a `C01` não cruzar, escolher outra empresa para a cena do administrador ou ajustar o orçamento dela no seed de demonstração | Tech Lead | Cena do `ML-I02`, que é o que cobre o perfil administrador |
| 5 | Rodar a geração até **sábado, 21/11**. Se não funcionar até lá, escrever as lições à mão com o corpus existente — o caminho de leitura da demonstração é idêntico | Tech Lead | Nada: é a regra de corte que impede a geração de virar risco |
| 6 | Decidir se a avaliação em memória vira ADR-011 separada | Equipe | Apenas a organização dos ADRs |
| 7 | Conferir os seis cards liberados (SUI-390/391/392/403/404/405) antes de decompor o plano | Tech Lead | Evitar redefinir escopo já existente |
| 8 | Calibrar os limiares de `ML-P02` e `ML-P03` contra a distribuição da base, em script Python ou R | Analista de Dados | Ativação dos gatilhos automáticos dessas duas lições — **fora do caminho crítico de 24/11** |

Decisões já tomadas e incorporadas ao documento: entrega integrada na `main` com os gates (Seção 7.7), histórico sintético semeado para a demonstração (Seção 8.2), corpus redigido em rascunho com IA e revisado em PR (Seção 8.1), crédito confirmado e tenant de plataforma `MAESTRO` para a geração (Seção 8.3), recorte de cinco lições cobrindo os três tipos e os três perfis (Seção 4.6), gatilhos de `ML-P02` e `ML-P03` por pedido na fase 1, com as regras automáticas especificadas e inativas (Seção 5.4), e piso de supressão de cinco aplicado ao denominador de toda estatística publicada (Seção 10.1).

## 14. Histórico de revisão

| Data | Versão | Autor | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 18/11/2026 | 1.0 | Rodrigo Neiland | — | Especificação inicial |
| 18/11/2026 | 1.1 | Rodrigo Neiland | Revisão independente | Acoplamento por evento substituído por leitura de dado persistido; avaliação de gatilho sob demanda; limiar absoluto; corte de aprovação, conformidade enunciado/rubrica, política por empresa em tempo de leitura, nota fora da MET-11 e custo de IA interno definidos |
| 18/11/2026 | 1.2 | Rodrigo Neiland | Equipe | Faseamento para entrega integrada com gates; gatilho por perfil de uso removido por não ter uso; cadeia de curadoria do corpus; histórico sintético da demonstração; crédito confirmado |
| 19/11/2026 | 1.3 | Rodrigo Neiland | Equipe | Correções após revisão do contrato do gateway e do motor de FinOps: tenant de plataforma `MAESTRO` para a geração; `ML-P02` e `ML-P03` por pedido na fase 1, com regras automáticas inativas; limiares de 85 % e 1 200 marcados como propostas não calibradas; limiar inventado de 80 % substituído pelas severidades reais de 70 % e 90 %; `ML-I02` passa a ler o alerta de `ORCAMENTO` persistido e fica restrito a `TENANT_ADMIN`; recorte da demonstração ampliado para cinco lições cobrindo os três tipos e os três perfis; afirmação errada sobre ausência de agendador corrigida; total de lições de 18 para 17 |
