# Definição e Priorização do Escopo do MVP

> **Versão:** 1.1<br>
> **Atualizado em:** 31/08/2026<br>
> **Status:** Proposto para validação com PO e equipe<br>
> **Responsável pela elaboração:** Scrum Master<br>
> **Backlog ordenado:** [backlog-priorizado.md](backlog-priorizado.md)

## 1. Objetivo

Definir o menor produto integrado capaz de validar se dados corporativos de uso de Inteligência Artificial podem ser transformados em informações confiáveis e acionáveis para colaboradores, gestores e diretores.

O recorte prioriza uma jornada mensal completa e repetível — ingestão, qualidade, cálculo, API, visualização e definição de ações — antes de ampliar o produto com automação avançada, múltiplas integrações ou recursos complementares de engajamento.

## 2. Documentos-base revisados

| Documento | Evidências utilizadas |
| --- | --- |
| `README.md` do repositório | Problema, proposta de valor, perfis, arquitetura, escopo inicial e itens já declarados fora do MVP. |
| `Plano PI IV - Ananditos.docx.pdf` | Product Vision, personas, necessidades, matriz RACI e backlog inicial de empresas, usuários, autenticação e AI Credits. |
| `Entendendo Andreia WINS.pdf` | Quatro pilares, 17 conjuntos de dados, falhas propositais, AI Maturity Score, ROI, etapas de ETL e diretrizes do produto. |
| `Entrevista QSOFT 1.1.docx` e `Entrevista QSOFT 1.2.docx` | Dores de negócio, Shadow AI, necessidade de indicadores confiáveis, microssegmentação, flexibilidade e foco em resultado. |
| `ReuniãoBriefing_MKTSTRAT_QSoft.docx` | Público externo, proposta de valor, crescimento, diferenciais e expectativa da QSOFT para a plataforma. |
| `Apresentação Institucional - QSOFT.pdf` | Posicionamento da empresa, competências em governança, dados, Analytics, IA e painéis orientados à decisão. |
| [ADRs](../architecture/adr/README.md) e [diagramas C4](../architecture/c4/01-contexto.md) | Limites, tecnologias, módulos, integrações e restrições arquiteturais já adotados. |

## 3. Product Vision consolidada

Para organizações que precisam ampliar o uso corporativo de IA com responsabilidade, a plataforma centraliza dados dispersos, padroniza indicadores e apresenta evidências de adoção, maturidade, custo, risco e produtividade. Diferentemente de soluções que mostram somente consumo técnico, o produto relaciona o uso de IA a decisões e resultados de negócio dentro do contexto de cada empresa, área e perfil.

## 4. Hipóteses a validar

### 4.1 Hipótese primária

Se dados de uso, custos, treinamento, segurança e produtividade forem ingeridos, tratados e apresentados por meio de indicadores padronizados e microssegmentados, então gestores e diretores conseguirão identificar desperdícios, riscos, lacunas de capacitação e sinais de retorno com mais rapidez e confiança do que utilizando informações fragmentadas.

### 4.2 Hipótese secundária

Se o colaborador visualizar a própria evolução e receber reconhecimento não punitivo por boas práticas, então terá maior clareza sobre como melhorar seu uso de IA.

A hipótese primária define o núcleo obrigatório do MVP. A hipótese secundária será validada em seguida, sem bloquear a primeira demonstração end-to-end.

## 5. Personas e decisões prioritárias

| Persona | Decisão que o MVP deve apoiar | Evidência mínima esperada |
| --- | --- | --- |
| Diretor / Administrador | Onde estão os maiores custos, riscos, diferenças de maturidade e oportunidades de retorno? | Visão consolidada por empresa, departamento e período. |
| Gestor | Quais áreas ou grupos precisam de capacitação, controle de custo ou melhoria de prática? | Visão de equipe com filtros, comparação contextual e evolução. |
| Colaborador | Como está meu uso de IA e onde posso melhorar? | Visão individual de consumo, alfabetização, evolução e alertas permitidos pelo perfil. |

O diretor e o gestor são os usuários prioritários para validar a hipótese primária. A visão do colaborador permanece no MVP porque completa a rastreabilidade dos indicadores e permite verificar autorização e privacidade por perfil.

## 6. Critérios de priorização

### 6.1 Filtros obrigatórios

Uma funcionalidade somente é classificada como essencial quando atende pelo menos uma das condições abaixo e não possui alternativa manual aceitável para a validação:

1. valida diretamente a hipótese primária;
2. habilita outra capacidade essencial;
3. protege isolamento entre empresas, autorização, privacidade ou integridade dos dados;
4. reduz um risco crítico da base, como duplicidade, moeda divergente, ausência ou inconsistência de dados;
5. é necessária para executar mensalmente a jornada completa, do recebimento dos dados à definição e ao acompanhamento de ações.

Para este MVP, **jornada completa mensal** significa importar e consolidar os dados do período, comparar o mês atual com o anterior e apresentar evolução de uso, gastos, economias estimadas, orçamento, maturidade, alfabetização em IA e produtividade. O ciclo termina com o registro de ações de custo, risco ou capacitação e deve poder ser repetido nos meses seguintes.

### 6.2 Pontuação ponderada

Cada item recebe notas de 1 a 5 nos critérios abaixo:

| Critério | Peso | Pergunta de avaliação |
| --- | ---: | --- |
| Valor para o usuário e o negócio | 30% | A capacidade ajuda uma persona a tomar uma decisão relevante? |
| Validação da hipótese | 20% | Produz evidência direta sobre valor, maturidade, custo, risco ou produtividade? |
| Habilitação de dependências | 20% | Desbloqueia outras entregas importantes? |
| Redução de risco | 20% | Reduz risco técnico, de dados, segurança, privacidade ou aceitação? |
| Viabilidade mensal no semestre | 10% | Pode ser entregue, operada e reprocessada mensalmente com os dados e a equipe disponíveis? |

`Pontuação = (Valor × 0,30) + (Hipótese × 0,20) + (Dependências × 0,20) + (Risco × 0,20) + (Viabilidade × 0,10)`

A pontuação orienta a comparação, mas não substitui dependências. Um item habilitador pode aparecer antes de outro com pontuação maior quando isso for necessário para manter uma sequência executável.

### 6.3 Classes de prioridade

| Classe | Definição |
| --- | --- |
| Must — Essencial | Sem o item, a hipótese primária não pode ser validada com segurança ou a solução não funciona de ponta a ponta. |
| Should — Próximo incremento | Entrega valor alto ou valida a hipótese secundária, mas o núcleo possui uma alternativa temporária. |
| Could — Melhoria | Enriquece a experiência ou a análise, sem impedir a validação do MVP. |
| Won't now — Futuro | Foi analisado e deliberadamente excluído deste MVP por custo, risco, privacidade ou falta de evidência. |

## 7. Escopo essencial do MVP — Must

### 7.1 Organização, identidade e acesso

- Cadastro mínimo de empresa, usuário e perfil.
- Autenticação com JWT e autorização por RBAC.
- Isolamento lógico por empresa e restrição das consultas conforme o perfil.
- Tratamento seguro de tentativas inválidas de autenticação.

### 7.2 Ingestão, qualidade e rastreabilidade

- Importação mensal recorrente dos 17 arquivos CSV fornecidos ao projeto.
- Validação de estrutura, tipos, chaves, datas e relacionamentos.
- Tratamento explícito de ausências, meses sem faturamento, moedas diferentes, textos inconsistentes, ferramentas descontinuadas e usuários sem uso de IA.
- Processamento idempotente, registro de rejeições e rastreabilidade por lote.
- Persistência dos dados válidos no PostgreSQL, respeitando a propriedade lógica dos módulos.
- Fechamento do período com comparação entre o mês atual e o anterior, sem impedir reprocessamentos auditáveis.

### 7.3 Indicadores indispensáveis

- Adoção e uso de IA por empresa, departamento, cargo e colaborador.
- Consumo de tokens, custo normalizado, orçamento e variação por período.
- Uso de ferramentas aprovadas e eventos de segurança disponíveis na base.
- AI Literacy com base em treinamentos e resultados disponíveis.
- Indicadores iniciais de produtividade para equipes de software.
- ROI inicial e transparente para o recorte de software, com premissas e limitações visíveis.
- AI Maturity Score padrão, composto por dimensões documentadas e comparado por microssegmentos.
- Evolução mensal de uso, gastos, orçamento, economia estimada, maturidade, alfabetização em IA e produtividade, sempre com fórmula e premissas identificáveis.

Correlação entre uso de IA e produtividade não deverá ser apresentada como causalidade comprovada.

### 7.4 API e visualização por perfil

- APIs REST para consultar indicadores agregados e séries históricas.
- Dashboard executivo para diretor/administrador.
- Dashboard de área e equipe para gestor.
- Visão individual para colaborador.
- Filtros por empresa, departamento, cargo e período, respeitando autorização.
- Exibição da origem, período, fórmula ou versão dos indicadores críticos.

Os filtros essenciais permanecem limitados aos necessários para validar as personas e a microssegmentação inicial. Filtros adicionais ficam registrados como evolução futura na seção 9.

### 7.5 Qualidade e validação end-to-end

- Testes automatizados das regras essenciais e da autorização.
- Verificação de isolamento entre empresas.
- Reconciliação de amostras dos indicadores com os dados de origem.
- Demonstração de pelo menos dois ciclos mensais consecutivos, incluindo comparação entre períodos e reprocessamento sem duplicidade.
- Demonstração completa da importação até a tomada de decisão e o registro de ações no dashboard.
- Registro do feedback de PO, equipe e representante da QSOFT.

## 8. Próximo incremento — Should

Estes itens serão iniciados após o núcleo end-to-end estar demonstrável e estável:

- Gateway de IA integrado a um único provedor, mantendo adaptadores para evolução futura.
- Registro de metadados de requisição, tokens, custo, latência, resultado e contexto organizacional.
- Alerta educativo de possível conteúdo sensível antes do envio ao provedor.
- AI Credits básico: critérios, saldo e histórico individual, sem restrição de acesso.
- Recomendações iniciais baseadas em regras, alertas de orçamento e notificações de ação.

Essas capacidades continuam previstas na arquitetura C4. A priorização altera a ordem de implementação, não a arquitetura adotada.

### 8.1 Comportamento provisório do gateway

- Toda solicitação deve passar por avaliação de risco e de custo antes de ser encaminhada ao provedor.
- O alerta educativo é apresentado somente quando houver um gatilho de risco ou custo; não em todos os envios.
- Conteúdo classificado como possível dado sensível solicita correção. O envio só é bloqueado quando uma política de segurança explicitamente aprovada determinar o bloqueio.
- A aproximação do orçamento mensal ou a previsão de estouro antes do fechamento do período gera alerta não punitivo ao colaborador e, conforme o perfil, ao gestor.
- No recorte provisório do MVP, ultrapassar uma meta financeira gera alerta, mas não bloqueio automático. A adoção de bloqueio por orçamento permanece pendente de decisão do PO e da governança.
- O resultado da avaliação e a ação do usuário devem ser auditáveis sem persistir conteúdo além do permitido pelas regras de privacidade.

Antes da implementação, PO e equipe deverão definir os limiares de custo, os níveis de risco que exigem bloqueio e os destinatários de cada alerta.

## 9. Melhorias — Could

- Missões, níveis, badges e ranking com regras avançadas.
- Modelos preditivos de uso, custo ou desempenho.
- Simulações de cenários e otimização de recursos.
- Filtros adicionais por setor, porte da empresa, senioridade, centro de custo, ferramenta ou modelo, situação de aprovação e grupos personalizados.
- Comparações avançadas entre períodos e coortes além da comparação mensal essencial.
- Biblioteca de prompts aprovados.
- Histórico privado e opcional de conversas para reutilização pelo próprio colaborador, com criptografia, retenção configurável, exclusão e controle de acesso.
- Recomendações personalizadas por modelos de Machine Learning.
- Relatórios executivos exportáveis e personalizações adicionais de dashboard.

O histórico privado é um benefício potencial, mas não integra o núcleo do MVP. Sua implementação exige validação de privacidade e LGPD e revisão da [ADR-007](../architecture/adr/ADR-007-privacidade-dados-ia.md), que atualmente adota minimização e não persistência integral de prompts e respostas.

## 10. Fora do MVP — Won't now

- Integração funcional simultânea com múltiplos provedores de IA.
- Integrações corporativas em tempo real com todas as ferramentas dos clientes.
- Plataforma completa de cursos, emissão de certificados ou LMS.
- Aplicativo móvel nativo.
- Benchmark público entre empresas concorrentes.
- ROI genérico e validado para todos os setores econômicos.
- Funcionalidades de Green AI e cálculo de consumo energético.
- Armazenamento obrigatório, irrestrito ou sem consentimento de prompts, respostas e conversas privadas.
- Bloqueio punitivo de acesso à IA baseado em AI Credits, ranking ou desempenho.

## 11. Critérios de sucesso do MVP

| Dimensão | Critério de validação |
| --- | --- |
| Dados | Os 17 arquivos são processados; registros válidos, rejeitados e ausentes são contabilizados; reprocessar um lote não duplica dados. |
| Confiabilidade | Uma amostra de indicadores críticos é reconciliada com a origem e apresenta fórmula, período e premissas. |
| Segurança | Testes demonstram que um usuário não acessa dados de outra empresa ou de perfil superior. |
| Valor | Pelo menos 80% dos avaliadores concluem os cenários de decisão definidos sem apoio técnico. |
| Usabilidade | Pelo menos 80% dos avaliadores classificam clareza e utilidade dos painéis com nota mínima 4 em uma escala de 1 a 5. |
| Hipótese | O PO e o representante da QSOFT identificam pelo menos uma ação de custo, risco ou capacitação apoiada pelos indicadores. |
| Recorrência mensal | Dois períodos consecutivos são processados e comparados; o segundo ciclo reutiliza o fluxo sem intervenção técnica extraordinária ou duplicidade. |

As metas percentuais são critérios propostos para o teste do MVP e deverão ser confirmadas pelo PO antes da execução da validação.

### 11.1 Ações esperadas a partir dos indicadores

| Categoria | Sinal apresentado pelo MVP | Exemplo de ação resultante |
| --- | --- | --- |
| Custo | Desvio de orçamento, licença subutilizada, modelo de alto custo ou previsão de estouro mensal. | Ajustar orçamento, rever licença, orientar uso de modelo ou definir acompanhamento antes do fechamento. |
| Risco | Ferramenta não aprovada, possível dado sensível ou evento de segurança. | Investigar o evento, orientar o colaborador e revisar política ou controle aplicável. |
| Capacitação | Baixa maturidade, AI Literacy ou produtividade em um microssegmento. | Direcionar treinamento, conteúdo ou recomendação para o público identificado. |

Cada ação registrada deve conter indicador de origem, segmento e período afetados, responsável, prazo, resultado esperado e estado de acompanhamento. O objetivo não é apenas mostrar métricas, mas permitir que custo, risco e capacitação sejam revistos a cada fechamento mensal.

## 12. Cenários de validação

1. O diretor compara o mês atual ao anterior, identifica a empresa ou área com maior desvio ou previsão de estouro do orçamento e registra uma ação de custo.
2. O gestor identifica um microssegmento com baixa maturidade ou AI Literacy e registra uma ação de capacitação com responsável e prazo.
3. O gestor encontra uma ocorrência de ferramenta não aprovada ou evento de segurança, identifica seu contexto e registra uma ação de risco.
4. O diretor consulta o ROI inicial de uma equipe de software e visualiza as premissas utilizadas.
5. O colaborador acessa somente a própria evolução, sem visualizar dados individuais não autorizados.
6. A equipe processa o mês seguinte, compara evolução, gastos e economias com o período anterior e comprova que o reprocessamento não duplica dados.

## 13. Governança do escopo

- Mudanças de itens Must exigem análise do impacto na hipótese e aprovação do PO.
- Um item Should ou Could somente entra em desenvolvimento quando não comprometer o incremento end-to-end atual.
- Novos itens devem receber pontuação pelos mesmos critérios antes de serem posicionados.
- Dependências e riscos devem ser revistos na Sprint Planning.
- Resultados, ações e prioridades devem ser revistos após cada fechamento mensal.
- O backlog detalhado no Jira deve manter a mesma ordem relativa do [backlog priorizado](backlog-priorizado.md).

## 14. Registro de revisão e aprovação

| Papel | Responsável | Estado | Evidência esperada |
| --- | --- | --- | --- |
| Product Owner | Gustavo Santos Abreu | Pendente | Aprovação do recorte e dos critérios de sucesso no Pull Request. |
| Scrum Master | Rodrigo Naohan Rodrigues Neiland | Elaborado | Documento e ordem do backlog preparados para revisão. |
| Tech Lead | Rodrigo Naohan Rodrigues Neiland | Verificado tecnicamente | Consistência preliminar com C4 e ADRs. |
| Equipe | Ananditos | Pendente | Revisão de viabilidade, dependências e capacidade no Pull Request. |
| Parceiro | Representante da QSOFT | Pendente para validação do produto | Confirmação dos cenários de negócio na próxima sessão de validação. |

O documento atende aos critérios documentais da task. A Definition of Done somente estará integralmente concluída após a aprovação do PO e da equipe ser registrada nesta seção.

## 15. Histórico

| Data | Versão | Alteração | Autor | Revisor |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Definição do recorte, critérios, itens futuros e validação do MVP. | Scrum Master | A definir |
| 31/08/2026 | 1.1 | Ciclo mensal, novos pesos, filtros futuros, conversas privadas condicionadas, alertas de risco e custo e ações esperadas. | Scrum Master | A definir |
