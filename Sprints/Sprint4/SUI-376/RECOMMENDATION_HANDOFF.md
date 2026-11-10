# Handoff analítico para SUI-315

O K-means da SUI-376 aprende somente padrões descritivos de três indicadores de uso. Ele **não aprende** eficácia de ações, produtividade, competência ou economia. A SUI-374 não encontrou feedback validado de recomendações. Por isso uma ação futura depende de regras versionadas, catálogo aprovado por empresa, evidências do período e autorização do usuário; o `profile_id` sozinho não basta.

| Perfil / evidência | Candidato para avaliação de produto | Condições antes de qualquer recomendação |
| --- | --- | --- |
| P01: mais tokens por requisição e menor diversidade de ferramentas | Verificar se existe ferramenta aprovada e adequada à área que a pessoa queira conhecer; oferecer apoio opcional se houver interesse. | Consultar catálogo e departamentos permitidos da própria empresa; não inferir dificuldade ou baixa competência a partir do perfil. |
| P02: menos tokens por requisição e maior diversidade de ferramentas | Manter acesso a ferramentas aprovadas; observar oportunidades FinOps apenas nos agregados autorizados. | Verificar licenças e política da empresa. Nunca atribuir faturamento de centro de custo à pessoa. |
| Qualquer perfil com erros, timeouts ou rate limits observados | Investigar fricção técnica antes de considerar capacitação. | Exigir cobertura de telemetria e causa observável; falha técnica não é julgamento da pessoa. |
| `NO_OBSERVED_USAGE`, `INSUFFICIENT_HISTORY` ou `EMPLOYMENT_STATUS_UNDATED` | Nenhum candidato orientado por perfil ML. | Preservar estado explícito; outras regras determinísticas devem ser identificadas separadamente. |

Esses candidatos derivam dos cenários ilustrativos `REF-01` a `REF-03` da SUI-374. O vínculo entre cada perfil e a evidência de uso é demonstrado pelos [casos de referência](CASOS_DE_REFERENCIA.md). A aprovação do catálogo e a adequação das ações ficam pendentes de validação com Guga e PO na SUI-315.

## Protocolo para avaliar o valor do perfil

1. Antes da avaliação, versionar o catálogo, fixar as regras de elegibilidade e acordar com Guga e PO quais ações são aceitáveis em cada cenário. Usar casos distintos dos exemplos que calibraram as regras.
2. Avaliar cada caso duas vezes com as mesmas evidências, políticas, cobertura e catálogo. Na primeira rodada, aplicar apenas as regras sem perfil. Na segunda, disponibilizar o perfil e suas características observadas e registrar se houve mudança na ação, na prioridade ou na justificativa.
3. Incluir dois colaboradores com perfis diferentes na mesma empresa, contextos de empresas diferentes e casos sem histórico ou evidência suficiente. Incluir uma oportunidade FinOps apenas no nível de agregação respaldado pela fonte de custos.
4. Registrar por caso a ação ou abstenção, a regra e sua versão, as evidências, a adequação julgada pelos revisores e qualquer sugestão indevida. Contar como indevida uma ação fora da política ou do escopo, sem cobertura suficiente ou que atribua custos agregados ao colaborador. Registrar também os casos em que o perfil não deveria mudar a ação.
5. Registrar valor inconclusivo quando a personalização não mostrar melhoria demonstrável de adequação frente à referência sem perfil, ou quando ela introduzir recomendações indevidas. Nesta entrega, a sensibilidade à escala e a composição dos grupos limitam a evidência à demonstração sintética.
