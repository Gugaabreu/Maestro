# Microlearning do Maestro — plano de backend

| Campo | Registro |
| --- | --- |
| Status | Planejamento para os cards de implementação |
| Revisão | 19/11/2026, a partir do plano de 18/11/2026 |
| Especificação | [Microlearning do Maestro](../../product/microlearning-maestro.md) |
| Arquitetura | [ADR-010](../../architecture/adr/ADR-010-modulo-aprendizado.md), [ADR-006](../../architecture/adr/ADR-006-integracao-provedores-ia.md) e [ADR-007](../../architecture/adr/ADR-007-privacidade-dados-ia.md) |

A SUI-389 define catálogo, formato, gatilhos, avaliação e arquitetura. As etapas abaixo orientam os cards que implementam a funcionalidade. Nomes de classes, rotas, DTOs, schema, códigos de erro e números de migrations permanecem decisões de implementação a confrontar com o repositório no card responsável. O OpenAPI deve ser revisado antes de o BFF ou o frontend dependerem de um contrato novo.

## Decisões para a fase 1

| Lição da demonstração | Oferta | Evidência usada |
| --- | --- | --- |
| ML-P01 | Automática | Ocorrência persistida e autorizada da própria pessoa, conforme a especificação. Usar evento de segurança associado à pessoa ou bloqueio de risco com categoria comprovada pela fonte quando a regra exigir ALTO/CRITICO. |
| ML-P02 | Por pedido | Escolha explícita dentro do catálogo do perfil. |
| ML-P03 | Por pedido | Escolha explícita dentro do catálogo do perfil. |
| ML-G01 | Contextual na tela | O backend confirma o indicador inconclusivo na visão autorizada do usuário. |
| ML-I02 | Automática para admin da empresa | Alerta de orçamento ativo já persistido da própria empresa, com o período e o estado disponíveis na origem. |

O catálogo funcional mantém nove técnicas e 17 combinações previstas de técnica e perfil. A demonstração de 24/11 prioriza as cinco lições da tabela. Para o ML-I02, a homologação deve identificar uma empresa e um período com alerta existente. Uma fixture, se necessária, deve ser sintética, isolada, identificada e reproduzir o fluxo de cálculo vigente.

As quatro etapas são teoria, conceito, prática e desafio. A conclusão requer os quatro passos registrados e um desafio submetido e avaliado. Um resultado desaprovado ainda permite concluir a lição. A rubrica determinística considera os critérios obrigatórios e devolve feedback derivado da curadoria. As transições e o limite de tentativas devem seguir a especificação e ser cobertos por testes de concorrência no card de implementação.

A teoria, o conceito, a rubrica e os exemplos fictícios de base vêm de curadoria versionada e revisada. A adaptação pode usar os exemplos e a linguagem definidos por perfil, sob o recorte confirmado de pré-geração offline. O corte operacional para a geração é sábado, 21/11/2026. Se a geração real não tiver conteúdo validado até o corte, publique o conteúdo curado revisado para a demonstração. A personalização contextual e seus limites por empresa continuam rastreados na SUI-391.

## Fronteiras do backend

O módulo proposto `aprendizado` assume catálogo, corpus, regras de oferta, progresso e avaliação. Usar o padrão `interfaces → application → domain ← infrastructure`, portas em `application/spi` e serviços em `application/internal`. Declarar as dependências efetivamente usadas a partir das interfaces públicas `metricas::api`, `governanca::api`, `gatewayia::api`, `organizacao::api` e `identidade::api`. Confirmar a necessidade de cada aresta com a construção do fluxo.

A avaliação de gatilho usa dados já persistidos. O backend confirma contexto de tela, estado do indicador e vínculos de acesso. Consultas de ofertas, detalhes ou sugestões são somente leitura. Uma operação explícita de aplicação, com método HTTP de escrita a definir no card, materializa a oferta e trata repetições de forma idempotente.

O caso de uso existente de recorrência, `ConsultarUsoRecorrente`, agrupa a empresa e o período. O resultado só sustenta leitura agregada da empresa. P02 e P03 funcionam por pedido na fase 1. Para uma evolução automática, aprovar os limiares de produto e verificar a existência da evidência pessoal antes de acionar a oferta. As faixas vigentes de 70% e 90% pertencem ao alerta FinOps. O ML-I02 lê o alerta `ORCAMENTO` da Governança e FinOps pelo `ConsultarAlertasFinOpsUseCase`.

O texto submetido no desafio é avaliado em memória. Persistem somente os resultados estruturados com referência à rubrica e os metadados necessários. Usar feedback com mensagens curadas, sem ecoar texto pessoal em resposta, logs, auditoria ou erro. A tarefa de validação deve comprovar a ausência de conteúdo integral de prompts e respostas em logs, auditoria e persistência.

## Etapas por card

| Etapa do plano | Card responsável | Entrega e validação |
| --- | --- | --- |
| 1. Fronteira de módulo e catálogo | SUI-392, guiada pelo ADR da SUI-389 | Declarar o módulo, API interna necessária e dependências permitidas. Modelar técnica, revisão e origem do conteúdo. Conferir o próximo número Flyway pela branch efetiva da tarefa. Cobrir limites modulares e esquema com os testes de arquitetura e PostgreSQL do projeto. |
| 2. Domínio da técnica e rubrica | SUI-390 e SUI-392 | Representar perfil, quatro passos, técnica e critérios objetivos. Manter exemplos e feedback versionados. Validar que critérios opcionais acrescentam orientação e que critérios obrigatórios determinam a aprovação do desafio. |
| 3. Domínio da oferta e execução | SUI-392 | Modelar transições, expiração, repetição e conclusão segundo a especificação. Vincular cada oferta à empresa, à pessoa, à edição da lição e ao contexto de deduplicação aprovado. Preservar a versão efetivamente apresentada para ler o progresso de ofertas antigas. |
| 4. Persistência e concorrência | SUI-392 | Desenhar persistência com chaves/FKs de tenant. A unicidade da oferta deve incluir empresa, pessoa, versão da lição e a janela ou a chave de ocorrência definida para aquele fluxo. Uma pessoa com mesmo identificador em duas empresas deve receber registros isolados. Repetições concorrentes na mesma empresa devem resolver à mesma oferta. Para unicidades de conteúdo global e por empresa, verificar o comportamento de chaves com nulo no PostgreSQL. |
| 5. Fontes de indicadores | SUI-392 e SUI-394 | Reusar os cálculos de MET-03 e MET-04 com o escopo autorizado da pessoa e as janelas comparáveis definidas pela especificação. Separar zero conclusivo, ausência e inconclusão. A recorrência empresarial fica fora do caso pessoal. |
| 6. Fontes de ocorrência e orçamento | SUI-392 e SUI-405 | Reusar fontes persistidas. Validar evento, período, empresa e vínculo da própria pessoa no ML-P01. A severidade de um alerta por risco é um campo distinto da categoria de risco original do prompt. Para orçamento, usar alerta de `ORCAMENTO` vigente no escopo da empresa e autorizado para `TENANT_ADMIN`. Se a interface pública existente não provar a ocorrência pessoal prevista, alinhar no card a leitura interna mínima ou usar o evento de segurança verificável da pessoa. |
| 7. Gatilhos e controle de oferta | SUI-392, SUI-403, SUI-404 e SUI-405 | Implementar a tabela da fase 1, com precedência, dispensa e deduplicação conforme a especificação. Testar P02/P03 sob pedido, o bloqueio de sinais de outra empresa/pessoa, G01 inconclusivo e I02 com e sem alerta ativo. O perfil de uso pode encaminhar para a lição que a pessoa pede no catálogo, seguindo a SUI-402. |
| 8. Contrato de ofertas e BFF | SUI-392 e SUI-403 | Definir OpenAPI e autenticação com os padrões vigentes. Separar consultas seguras de comandos que persistem oferta, progresso, dispensa ou resultado. O BFF encaminha operações em lista fechada e escopo derivado da sessão. Cobrir consulta que não escreve, pedidos repetidos, outra pessoa na própria empresa e acesso entre empresas. |
| 9. Entrega da lição e progresso | SUI-392 e SUI-403 | Abrir a versão vinculada à oferta e registrar passos, dispensa e utilidade no backend. Exibir citação autorizada da política do tenant quando houver trecho curado. A leitura e o progresso pessoais pertencem à própria pessoa. |
| 10. Avaliação determinística e referência de indicadores | SUI-392 e SUI-394 | Avaliar em memória na fase 1, sem gateway na submissão. Persistir critérios atendidos, resultado e dados técnicos mínimos. Na conclusão, congelar a referência anterior conforme a especificação e guardar a cobertura e versão necessárias à comparação. Nova tentativa não reescreve a referência concluída. Validar transições e tentativa simultânea usando transação ou controle de concorrência do desenho aprovado. |
| 11. Agregados e catálogo | SUI-394 | Entregar evidência por lição ao gestor do departamento autorizado e ao administrador da própria empresa. Preservar supressão por estatística, versão, período e denominadores. Aplicar apenas o critério de classificação revisado da SUI-394 e documentar seu limite descritivo. |
| 12. Geração prévia e contingência | SUI-391 | Gerar a partir de curadoria publicada via `GerarRespostaIaUseCase`. Conferir formato, versão e aderência à rubrica antes de publicar. Testar recusa, resposta incompleta, indisponibilidade e contingência curada com provedor simulado. A execução real e seus metadados mínimos são evidência separada. |
| 13. Conteúdo e massa sintética | SUI-390, SUI-394 e SUI-393 | Versionar as técnicas e rubricas curadas após revisão da equipe. Preparar histórico sintético com escopo C01 em fixture de homologação isolada, sem alterar históricos do MVP. Cobrir alcance, dado inconclusivo, denominadores baixos e publicação de conteúdo curado para a demonstração. |
| 14. Arquitetura e homologação | SUI-389, SUI-392 e SUI-393 | Registrar a decisão arquitetural e atualizar o C4 conforme o módulo materializado. Fechar os testes de módulo, persistência, escopo, privacidade, fallback e fluxo pelo navegador. Vincular o SHA e as evidências à candidata. |

### Agregados e medidas de aprendizagem

O gestor lê o catálogo agregado do departamento autorizado. O administrador da empresa lê o catálogo e os agregados da própria empresa. Colaborador, gestor e administrador da empresa acessam a própria prática quando a lição faz parte do catálogo do perfil. O administrador de plataforma só participa da operação técnica específica aprovada para geração na SUI-391. Respostas individuais ficam fora das visões agregadas.

A publicação exige cinco concluintes para o agregado departamental, cinco respondentes para a nota média de utilidade e cinco tentativas avaliadas para a taxa de aprovação. A SUI-394 documenta a população e aplica o piso ao denominador próprio de cada estatística publicada. A supressão apresenta ausência por proteção, com estado próprio. Tentativas repetidas de uma pessoa não formam uma amostra de pessoas. A variação compara janelas de mesma duração com dados conclusivos em ambas, usando os indicadores vigentes e a referência anterior registrada.

Utilidade percebida, resultado de desafio e variação de indicador são medidas separadas. A nota da lição não alimenta a MET-11. A classificação prevista na SUI-394 deve usar amostra mínima e regra explícita aprovada para “ajudou”, “sem evidência” e “não ajudou”, associada à evidência observada. O resultado não atribui causa à lição.

### Contexto técnico da geração prévia

Na SUI-391, provisionar e validar o tenant técnico `MAESTRO` e um usuário autorizado antes da geração real. O contrato existente exige tenant e usuário. O tenant técnico precisa estar cadastrado e isolado da base de clientes, e o catálogo do gateway precisa autorizar o modelo para ele. A geração segue políticas de autorização, limites, timeout, auditoria e atribuição de metadados do gateway. A escolha do canal operacional, das autorizações e da configuração deve ser revisada nesse card. Não registrar chaves, credenciais, texto pessoal ou respostas integrais do provedor.

A geração usa corpus revisado e conteúdo sintético. Validar estrutura, procedência, restrições pedagógicas e os critérios obrigatórios antes de publicar cada versão. Comprovar que os consumos internos da geração são atribuídos ao tenant técnico, sem contaminar indicadores de clientes. Se a capacidade real ou revisão não estiver pronta no corte de 21/11, a demonstração usa as lições curadas revisadas e registra o motivo.

## Verificação de cada implementação

- Rodar a suíte focada nos contratos alterados, na regra de domínio atingida e nos escopos autorizados. Para migrações ou FKs de isolamento, rodar também o perfil PostgreSQL existente.
- Rodar `mvn clean verify` ao final das alterações de backend. Registrar cobertura e complexidade efetivamente obtidas no JaCoCo. O projeto já tem gates de 86% de linhas, 90% de branches e complexidade máxima 10 por método.
- Para BFF e frontend, rodar as suítes e o build aplicáveis. Exercitar as cinco lições da demonstração na candidata, incluindo ausência de alerta, dados inconclusivos e conteúdo curado de contingência.
- Publicar resultado observado, SHA e contexto de teste. Identificar evidência técnica, revisão do conteúdo e aceite do PO como verificações distintas.
