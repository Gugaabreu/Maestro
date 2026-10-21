# ADR-007 — Minimização e proteção dos dados nas interações com IA

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 26/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Rodrigo Neiland e Equipe Ananditos |
| Escopo | Conteúdo e metadados das interações com IA |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

O uso de ferramentas abertas de IA pode fazer com que colaboradores enviem informações corporativas, pessoais ou confidenciais para serviços externos. Esse comportamento está relacionado ao problema de Shadow AI identificado no projeto.

Ao mesmo tempo, a plataforma precisa produzir indicadores de custo, produtividade, segurança e maturidade. Para isso, não é necessário armazenar integralmente todas as conversas.

O armazenamento indiscriminado de prompts e respostas aumentaria os riscos de exposição, acesso indevido e utilização de dados para finalidades diferentes daquelas apresentadas ao usuário.

## Direcionadores da decisão

* Redução do risco associado a Shadow AI e envio de conteúdo corporativo.
* Necessidade de calcular custo, consumo, segurança e maturidade.
* Minimização da coleta e da retenção de dados pessoais e confidenciais.
* Auditoria suficiente sem armazenar conversas completas.
* Separação dos dados por empresa e restrição por perfil.

## Decisão

A plataforma adotará o princípio de minimização dos dados armazenados.

Por padrão, não serão persistidos:

* texto integral do prompt;
* resposta integral do modelo;
* arquivos enviados ao modelo;
* credenciais;
* informações sensíveis detectadas durante a análise.

Serão armazenados apenas os metadados necessários para métricas e auditoria, como:

* identificador do usuário;
* empresa e departamento;
* provedor, ferramenta e modelo;
* tokens consumidos;
* custo estimado;
* latência;
* sucesso ou falha;
* data e horário;
* categoria de risco;
* ação tomada pelo sistema.

O conteúdo do prompt poderá permanecer temporariamente na memória somente durante a análise e o envio. Logs técnicos não deverão registrar o conteúdo completo.

Quando a análise identificar possível dado sensível:

1. a solicitação será interrompida antes do envio;
2. o usuário receberá uma explicação do risco;
3. o usuário deverá corrigir ou remover a informação;
4. somente a nova versão poderá seguir para o provedor;
5. o evento de risco será registrado sem armazenar o conteúdo detectado.

As políticas de retenção dos metadados deverão ser configuráveis por empresa. Antes de uso em produção, as regras deverão passar por revisão de segurança, privacidade e LGPD.

## Alternativas consideradas

### Armazenar todas as conversas

Facilitaria auditorias detalhadas, mas aumentaria significativamente os riscos de privacidade, segurança e exposição de dados corporativos.

### Não armazenar nenhum dado

Reduziria riscos, mas impossibilitaria cálculos de custo, maturidade, uso e segurança.

### Remover automaticamente dados sensíveis

Poderia melhorar a experiência, mas uma remoção incorreta poderia alterar o significado da solicitação. No MVP, será preferível pedir que o usuário faça a correção.

### Apenas alertar e permitir o envio original

Não escolhido porque permitiria que o dado detectado fosse enviado ao provedor mesmo após a identificação do risco.

## Justificativa técnica e de negócio

Metadados de uso são suficientes para a maior parte dos indicadores do MVP. Excluir prompts e respostas integrais reduz a superfície de exposição, enquanto a interrupção educativa de conteúdo potencialmente sensível protege a empresa antes que o dado deixe o ambiente controlado.

Para o negócio, a decisão permite governança e FinOps sem transformar a plataforma em um repositório de conversas confidenciais, reduzindo impacto de incidentes e reforçando o uso responsável.

## Consequências

### Positivas

* redução da quantidade de dados sensíveis armazenados;
* menor impacto em caso de vazamento;
* suporte aos indicadores sem registrar conversas completas;
* maior transparência para o usuário;
* estímulo a boas práticas de utilização de IA.

### Negativas e trade-offs

* investigações posteriores terão menos contexto;
* classificações incorretas podem gerar alertas desnecessários;
* sem o conteúdo não será possível avaliar detalhadamente a qualidade do prompt;
* diferentes empresas poderão exigir políticas distintas;
* a solução não garante conformidade legal automaticamente.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Classificação de risco produzir falso positivo | Médio | Explicar o alerta, permitir correção e avaliar métricas de qualidade. |
| Dado sensível aparecer em logs ou exceções | Alto | Sanitizar logs, revisar observabilidade e adicionar testes específicos. |
| Metadados permitirem reidentificação indevida | Alto | Restringir acesso, minimizar campos e aplicar retenção por empresa. |
| Ausência do conteúdo limitar investigação | Médio | Registrar categoria, ação, horário e identificadores técnicos sem conteúdo. |
| Política de retenção inadequada | Alto | Definir retenção antes da produção e revisar segurança, privacidade e LGPD. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | A plataforma envia ao provedor somente solicitações autorizadas e registra metadados. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Afeta a relação API–Provedor, a persistência de metadados no PostgreSQL e a auditoria. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Define regras para Gateway de IA, Governança e FinOps, Identidade e Acesso e persistência modular. |

## Critérios de conformidade

* Prompts e respostas não poderão aparecer nos logs.
* Metadados deverão estar vinculados à empresa correta.
* Eventos de segurança não deverão armazenar o dado sensível detectado.
* Usuários deverão ser informados quando uma solicitação for interrompida.
* O acesso aos eventos deverá ser restrito por perfil.
* Dados deverão possuir uma política de retenção definida antes da produção.
* A equipe deverá testar tentativas de acesso entre empresas diferentes.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 26/08/2026 | 0.1 | Rodrigo Neiland | Não registrado | Registro inicial |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Documento padronizado e alinhado à minimização de dados |
