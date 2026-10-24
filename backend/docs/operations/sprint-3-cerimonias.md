# Sprint 3 — evidências de Planning e acompanhamento

## Finalidade e fontes

Este registro atende à SUI-255 e consolida evidências que já existem no Jira.
Ele não recria atas, presenças ou impedimentos que não tenham sido registrados.

- Task de rastreabilidade: [SUI-255](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-255).
- Antecedente substituído: [SUI-96](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-96).
- Sprint: `SUI Sprint 3`, configurada no Jira para 06/10/2026 a 23/10/2026.
- Fonte consultada: configuração e backlog da Sprint 3 no Jira em 23/10/2026.

O Jira é a fonte de verdade de escopo, estimativas, responsáveis, status e
vínculos de trabalho. Este documento é um índice legível dessa evidência, não
uma substituição do histórico do Jira.

## Planning

### Participação, pauta e técnica

| Aspecto | Registro |
|---|---|
| Participantes | Quatro integrantes da equipe. Os nomes não são reproduzidos aqui para evitar dados pessoais desnecessários; permanecem nos acessos autorizados do Jira. |
| Data da Planning | Não registrada como data de reunião no dado acessível do Jira. A configuração da Sprint iniciou em 06/10/2026; isso não é declarado como horário da cerimônia. |
| Pauta | Definir o incremento do MVP 1, selecionar o escopo rastreável no Jira, estimar itens e registrar dependências/qualidade necessários para a entrega. |
| Técnica de estimativa | Planning Poker com escala Fibonacci limitada a 8 pontos. |
| Objetivo da Sprint | Entregar o MVP 1 do MAESTRO até 23/10/2026 com 10 métricas de inovação reconciliadas sobre 17 CSVs tratados, APIs e dashboards por perfil, isolamento multiempresa, integração ponta a ponta e evidências de homologação. |

### Compromisso e capacidade registrada

O snapshot consultado contém 35 issues na Sprint 3. Trinta e quatro possuem
estimativa, totalizando 245 pontos; a [SUI-371](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-371)
não possui estimativa registrada. Esses números representam o escopo estimado
que consta no Jira, não uma capacidade individual em horas — essa informação
não foi registrada e não deve ser inferida.

O conjunto de itens e respectivos pontos pode ser reproduzido pela consulta
Jira `project = SUI AND sprint = 38 ORDER BY key ASC`. Como itens podem entrar
na Sprint após a Planning, esta consulta é evidência do backlog configurado em
23/10/2026, e não alegação de que todos estavam presentes na reunião inicial.

Principais frentes rastreadas no backlog:

| Frente | Evidências no Jira |
|---|---|
| Métricas, API e RBAC | [SUI-352](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-352), [SUI-353](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-353), [SUI-354](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-354), [SUI-355](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-355), [SUI-356](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-356), [SUI-357](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-357), [SUI-359](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-359), [SUI-360](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-360), [SUI-361](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-361) |
| Qualidade e arquitetura | [SUI-363](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-363), [SUI-364](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-364), [SUI-365](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-365), [SUI-366](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-366), [SUI-367](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-367), [SUI-368](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-368), [SUI-369](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-369) |
| Integração e homologação | [SUI-228](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-228), [SUI-258](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-258), [SUI-259](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-259), [SUI-260](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-260), [SUI-98](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-98) |
| Dados e experiências do MVP | [SUI-308](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-308), [SUI-309](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-309), [SUI-311](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-311), [SUI-351](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-351), [SUI-370](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-370), [SUI-371](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-371), [SUI-372](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-372) |

## Dailies e acompanhamento

Não houve Daily Scrum formal na Sprint 3. Portanto, não existem atas, capturas
ou gravações de Dailies a anexar e este documento não fabrica registros
cronológicos de cerimônias não realizadas.

O acompanhamento efetivamente utilizado ocorreu no Jira, por meio dos status,
descrições, estimativas, vínculos e evidências das issues da Sprint. Essa é uma
evidência de acompanhamento do trabalho, mas não é apresentada como Daily Scrum.

## Decisões, impedimentos e rastreabilidade

| Registro | Evidência/decisão | Task relacionada | Situação |
|---|---|---|---|
| Planejamento de escopo | O escopo é rastreado pela Sprint 3 no Jira; itens adicionados posteriormente não são retroativamente apresentados como decisão da Planning. | SUI-255, SUI-257 | Confirmado. |
| Estimativas | Planning Poker até 8 pontos; SUI-371 segue sem estimativa no snapshot consultado. | SUI-371, SUI-257 | Pendente de estimativa ou justificativa no Jira. |
| Acompanhamento diário | Não houve Daily Scrum formal. | SUI-255 | Confirmado pela equipe; não há impedimento de cerimônia a vincular. |
| Evidências de implementação | Builds, relatórios e documentos técnicos permanecem vinculados às respectivas tasks, em vez de duplicados nesta ata. | SUI-351 a SUI-372 | Confirmado por rastreabilidade. |

## Revisão de segurança e acesso

- O documento não contém senhas, tokens, credenciais, gravações ou dados de
  colaboradores além da informação agregada de que participaram quatro pessoas.
- Os links apontam para o Jira da equipe, cujo acesso é controlado pela
  autenticação da Atlassian.
- A ausência de data formal da Planning e de capacidade individual é explícita;
  essas informações não foram estimadas nem preenchidas retroativamente.

## Pendências para encerramento da SUI-255

1. Registrar no Jira a data da Planning, caso exista em uma evidência externa
   verificável.
2. Estimar ou justificar a ausência de estimativa da SUI-371.
3. Anexar este documento ou referenciá-lo na SUI-255 e confirmar o acesso dos
   quatro integrantes.
