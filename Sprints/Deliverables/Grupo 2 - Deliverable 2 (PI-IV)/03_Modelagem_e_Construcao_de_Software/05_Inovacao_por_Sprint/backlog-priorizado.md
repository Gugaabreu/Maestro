# Backlog Priorizado do MVP

> **Versão:** 1.1<br>
> **Atualizado em:** 31/08/2026<br>
> **Status:** Proposto para validação com PO e equipe<br>
> **Escopo de referência:** [mvp-scope.md](mvp-scope.md)

## 1. Regra de ordenação

O backlog é ordenado em quatro passos:

1. itens **Must** precedem **Should**, **Could** e **Won't now**;
2. dentro de uma classe, dependências habilitadoras são posicionadas antes das capacidades dependentes;
3. em seguida, utiliza-se a pontuação ponderada de valor, hipótese, dependências, redução de risco e viabilidade;
4. empates são resolvidos pelo maior risco reduzido e, depois, pela maior viabilidade.

As notas variam de 1 a 5 e utilizam a fórmula registrada no [Escopo do MVP](mvp-scope.md#62-pontuação-ponderada).

## 2. Backlog ordenado

| Ordem | ID | Item | Classe | V | H | D | R | F | Pontuação | Dependências |
| ---: | --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 1 | PBI-001 | Organizações e isolamento lógico | Must | 5 | 4 | 5 | 5 | 4 | 4,70 | Nenhuma |
| 2 | PBI-002 | Usuários, JWT e RBAC | Must | 5 | 4 | 5 | 5 | 4 | 4,70 | PBI-001 |
| 3 | PBI-003 | Ingestão em lote dos 17 CSVs | Must | 5 | 5 | 5 | 5 | 3 | 4,80 | PBI-001 |
| 4 | PBI-004 | Qualidade, normalização, idempotência e rastreabilidade | Must | 5 | 5 | 5 | 5 | 3 | 4,80 | PBI-003 |
| 5 | PBI-005 | Indicadores de adoção, uso e consumo | Must | 5 | 5 | 4 | 4 | 4 | 4,50 | PBI-003, PBI-004 |
| 6 | PBI-006 | FinOps, moeda, custos e orçamento | Must | 5 | 5 | 3 | 5 | 3 | 4,40 | PBI-003, PBI-004 |
| 7 | PBI-007 | Indicadores de governança e segurança | Must | 4 | 4 | 3 | 5 | 4 | 4,00 | PBI-003, PBI-004 |
| 8 | PBI-008 | Indicador de AI Literacy | Must | 4 | 4 | 3 | 3 | 4 | 3,60 | PBI-003, PBI-004 |
| 9 | PBI-009 | Produtividade e ROI inicial de software | Must | 5 | 5 | 2 | 5 | 2 | 4,10 | PBI-005, PBI-006 |
| 10 | PBI-010 | AI Maturity Score microssegmentado | Must | 5 | 5 | 2 | 4 | 3 | 4,00 | PBI-005 a PBI-009 |
| 11 | PBI-011 | APIs REST agregadas e filtradas por autorização | Must | 5 | 4 | 5 | 4 | 4 | 4,50 | PBI-002, PBI-005 a PBI-010 |
| 12 | PBI-012 | Dashboards de diretor, gestor e colaborador | Must | 5 | 5 | 3 | 3 | 4 | 4,10 | PBI-011 |
| 13 | PBI-013 | Validação end-to-end, testes e aceite do núcleo | Must | 5 | 5 | 5 | 5 | 4 | 4,90 | PBI-001 a PBI-012 |
| 14 | PBI-014 | Gateway com um provedor real de IA | Should | 4 | 4 | 2 | 4 | 3 | 3,50 | PBI-002 |
| 15 | PBI-015 | Metadados, tokens, custo e latência do gateway | Should | 4 | 4 | 3 | 4 | 4 | 3,80 | PBI-014, PBI-006 |
| 16 | PBI-016 | Validação de risco e alertas educativos no gateway | Should | 4 | 3 | 2 | 5 | 3 | 3,50 | PBI-014 |
| 17 | PBI-017 | AI Credits básico: critérios, saldo e histórico | Should | 3 | 3 | 2 | 2 | 4 | 2,70 | PBI-002, PBI-008 |
| 18 | PBI-018 | Recomendações iniciais baseadas em regras | Should | 4 | 3 | 2 | 3 | 4 | 3,20 | PBI-010, PBI-012 |
| 19 | PBI-019 | Notificações de ação e alerta de orçamento | Should | 3 | 3 | 2 | 2 | 4 | 2,70 | PBI-006, PBI-018 |
| 20 | PBI-020 | Gamificação avançada: missões, níveis e ranking | Could | 3 | 2 | 1 | 2 | 3 | 2,20 | PBI-017 |
| 21 | PBI-021 | Modelos preditivos de uso, custo ou desempenho | Could | 4 | 3 | 1 | 3 | 2 | 2,80 | PBI-004 a PBI-010 |
| 22 | PBI-022 | Simulações what-if e otimização de recursos | Could | 4 | 3 | 1 | 3 | 2 | 2,80 | PBI-006, PBI-021 |
| 23 | PBI-023 | Biblioteca de prompts aprovados | Could | 3 | 2 | 1 | 2 | 3 | 2,20 | PBI-002 |
| 24 | PBI-024 | Histórico privado de conversas reutilizáveis | Could | 4 | 2 | 1 | 1 | 2 | 2,20 | PBI-002, PBI-014, revisão da ADR-007 |
| 25 | PBI-025 | Exportação de relatórios e personalização adicional | Could | 3 | 2 | 1 | 1 | 4 | 2,10 | PBI-012 |

Legenda: **V** = valor; **H** = validação da hipótese; **D** = habilitação de dependências; **R** = redução de risco; **F** = viabilidade.

## 3. Critérios de aceite resumidos

| ID | Resultado verificável |
| --- | --- |
| PBI-001 | Empresa pode ser cadastrada e toda entidade corporativa mantém identificador de organização; consultas entre empresas são negadas. |
| PBI-002 | Usuário autentica, recebe JWT e acessa somente operações permitidas ao seu papel; tentativas inválidas são tratadas e testadas. |
| PBI-003 | Os 17 arquivos são recebidos como lote mensal, validados e carregados sem edição manual prévia; o fluxo aceita pelo menos dois meses consecutivos. |
| PBI-004 | Valores ausentes, câmbio, textos inconsistentes, meses faltantes e registros sem correspondência seguem regras documentadas; reprocessar qualquer mês não duplica registros; rejeições e lotes são auditáveis. |
| PBI-005 | Adoção, usuários ativos, ferramentas, tokens, sucesso e erro podem ser consultados por segmento, mês e evolução em relação ao período anterior. |
| PBI-006 | Custos em moedas diferentes são normalizados com taxa e data identificáveis; gastos, orçamento, desvio, economia estimada e previsão de estouro são calculados por período com premissas visíveis. |
| PBI-007 | Uso de ferramenta aprovada e eventos de segurança são consolidados sem expor conteúdo integral de prompts. |
| PBI-008 | AI Literacy é calculado a partir de treinamentos, com fórmula, versão e dados ausentes identificáveis. |
| PBI-009 | Indicadores de uso e entrega de software são correlacionados; ROI apresenta custo, benefício estimado, premissas e limitação de causalidade. |
| PBI-010 | Score padrão é reproduzível, versionado e filtrável por empresa, área, cargo ou faixa definida, com evolução mensal consultável. |
| PBI-011 | Endpoints retornam agregados e séries históricas; testes comprovam autorização e isolamento. |
| PBI-012 | Cada persona conclui seus cenários prioritários em interface responsiva e visualiza somente o escopo autorizado. |
| PBI-013 | Dois ciclos mensais completos são demonstrados; comparação entre períodos e reprocessamento são verificados; testes passam; indicadores são reconciliados; ações de custo, risco e capacitação, feedback e aprovação ficam registrados. |
| PBI-014 | Solicitação autenticada é enviada por um adaptador a um provedor configurado, com timeout e erro controlados. |
| PBI-015 | Cada solicitação registra somente metadados permitidos e alimenta os indicadores de consumo. |
| PBI-016 | Toda solicitação é avaliada antes do envio; alertas aparecem apenas quando um gatilho de risco ou custo é detectado; bloqueio ocorre somente por política explícita de segurança, e a decisão é auditada. |
| PBI-017 | Regra aprovada concede créditos; colaborador consulta saldo e histórico; créditos não bloqueiam acesso à IA. |
| PBI-018 | Pelo menos uma recomendação explicável é gerada a partir de regra e indicador identificáveis. |
| PBI-019 | Usuário e gestor recebem avisos conforme o perfil, inclusive quando a projeção indica estouro do orçamento mensal; avisos não são duplicados e não bloqueiam automaticamente por custo. |
| PBI-020 | Missões, níveis e ranking respeitam visibilidade e uso não punitivo definidos pelo produto. |
| PBI-021 | Modelo possui alvo, base, divisão de treino/teste e métrica de avaliação documentados antes da integração. |
| PBI-022 | Cenário informa variáveis, restrições, resultado e comparação com a situação de referência. |
| PBI-023 | Usuário autorizado consulta prompts aprovados sem acesso a conversas privadas. |
| PBI-024 | Colaborador opta pelo histórico, acessa e reutiliza somente as próprias conversas e pode excluí-las; conteúdo é criptografado, possui retenção definida e não é exposto a outro usuário ou administrador sem base e política explícitas. |
| PBI-025 | Relatório exportado preserva filtros, período, fórmulas e origem dos dados exibidos. |

O PBI-024 só poderá ser refinado para desenvolvimento após validação de privacidade e LGPD e revisão da ADR-007, atualmente orientada à minimização e à não persistência integral de prompts e respostas.

## 4. Fila futura — Won't now

| Ordem futura | ID | Item | Motivo da exclusão do MVP |
| ---: | --- | --- | --- |
| 1 | FUT-001 | Múltiplos provedores de IA em produção | Um provedor e uma interface de adaptação validam a integração com menor esforço e risco. |
| 2 | FUT-002 | Integrações corporativas em tempo real | Os 17 CSVs permitem validar a hipótese sem depender dos sistemas dos clientes. |
| 3 | FUT-003 | ROI genérico para todos os setores | A base oferece evidência mais consistente para um recorte inicial de equipes de software. |
| 4 | FUT-004 | LMS, cursos e certificações completos | Pode ser atendido temporariamente por recomendação ou link para plataformas externas. |
| 5 | FUT-005 | Aplicativo móvel nativo | A aplicação web responsiva cobre o primeiro ciclo de validação. |
| 6 | FUT-006 | Green AI e estimativa energética | Dados e método ainda não estão suficientemente definidos. |
| 7 | FUT-007 | Benchmark público entre empresas | Conflita com a diretriz de comparação contextual por microssegmentos. |
| 8 | FUT-008 | Armazenamento obrigatório ou sem controles de conversas | Amplia risco de privacidade e não oferece consentimento, retenção, exclusão ou isolamento adequados. |
| 9 | FUT-009 | Bloqueio punitivo por créditos ou desempenho | Contraria o princípio de gamificação não punitiva adotado para o produto. |

## 5. Incrementos recomendados

| Incremento | Objetivo | Itens | Saída demonstrável |
| --- | --- | --- | --- |
| A — Fundação confiável | Garantir organização, acesso e dados utilizáveis. | PBI-001 a PBI-004 | Ciclo mensal importado, reprocessável, auditável e isolado por empresa. |
| B — Evidência de valor | Calcular indicadores centrais e scores. | PBI-005 a PBI-010 | KPIs, FinOps, ROI e maturidade reconciliados. |
| C — MVP validável | Entregar informações às personas e validar a hipótese. | PBI-011 a PBI-013 | Dois meses comparados, dashboards por perfil, ações registradas e teste end-to-end aprovado. |
| D — Uso controlado de IA | Capturar eventos reais com segurança educativa. | PBI-014 a PBI-016 | Uma solicitação real, metadados e alerta de risco. |
| E — Engajamento | Validar reconhecimento e orientação. | PBI-017 a PBI-019 | Créditos básicos, recomendação e notificação. |

O incremento **C** representa a fronteira mínima para validação da hipótese primária. Os incrementos **D** e **E** são os primeiros candidatos após essa validação.

## 6. Rastreabilidade com o backlog inicial

| Referência do plano original | Destino neste backlog |
| --- | --- |
| US1-T1 a US1-T4 — Empresa | PBI-001, distribuído entre domínio, API, interface e testes. |
| US2-T1 a US2-T4 e US3-T1 a US3-T3 — Usuário, RBAC e autenticação | PBI-002, com critérios consolidados de segurança e teste. |
| US4-T1 a US4-T3 e US5-T1 a US5-T3 — Motor e telas de AI Credits | PBI-017 e PBI-020, posicionados após o núcleo analítico. |

Os demais PBIs consolidam funcionalidades presentes na Product Vision, nas personas, na descrição dos dados, nos ADRs e nos diagramas C4, mas ainda não detalhadas no backlog inicial do plano.

## 7. Regras para manutenção no Jira

- Mapear cada PBI deste documento para uma épica ou história do Jira antes da Sprint Planning correspondente.
- Manter os itens Must acima dos Should e Could.
- Não iniciar PBI dependente antes de a dependência atender sua Definition of Done.
- Refinar esforço e critérios de aceite com PO, Tech Lead, Tester e responsável pelos dados.
- Recalcular a pontuação quando surgir nova evidência de cliente, risco ou capacidade.
- Registrar qualquer alteração de classe ou ordem no histórico abaixo.

## 8. Revisão e aprovação

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Scrum Master | PO e equipe a definir | Aguardando revisão no Pull Request |
| 31/08/2026 | 1.1 | Scrum Master | PO e equipe a definir | Refinamentos incorporados; aguardando revisão no Pull Request |

A priorização não deve ser marcada como aprovada até que o PO confirme o recorte e a equipe confirme a viabilidade da ordem proposta.
