# ADR-006 — Integração extensível com provedores de Inteligência Artificial

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 26/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Rodrigo Neiland e Equipe Ananditos |
| Escopo | Módulo Gateway de IA e integração com provedor externo |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

O MVP terá um modelo híbrido: a plataforma analisará dados corporativos e também permitirá que colaboradores utilizem um modelo de IA por meio de um gateway controlado.

A primeira versão integrará apenas um provedor real. Entretanto, a proposta da QSOFT é atender diferentes empresas, que poderão utilizar fornecedores e modelos distintos.

Uma integração direta das regras de negócio com a API de um único fornecedor criaria dependência tecnológica e dificultaria futuras substituições.

A plataforma também deverá registrar consumo, custo, latência, sucesso, falhas e possíveis riscos, sem utilizar AI Credits como mecanismo de bloqueio financeiro.

## Direcionadores da decisão

* Integração funcional com um provedor real no MVP.
* Possibilidade de substituir ou adicionar provedores no futuro.
* Proteção das credenciais e prevenção de chamadas diretas pelo frontend.
* Registro uniforme de tokens, custos, latência, falhas e risco.
* Análise de conteúdo sensível antes do envio.

## Decisão

O backend utilizará uma abstração interna chamada, por exemplo, `AiProvider`.

Essa interface representará operações comuns, como:

* enviar uma solicitação;
* selecionar um modelo;
* receber a resposta;
* obter consumo de tokens;
* identificar tempo de resposta;
* mapear falhas do provedor.

O primeiro fornecedor será implementado por meio de um adaptador específico. Controllers e regras de negócio não deverão utilizar diretamente classes, formatos ou bibliotecas do fornecedor.

Antes do envio, o gateway realizará uma análise de risco. Caso detecte possível dado sensível, a solicitação não será encaminhada imediatamente. O usuário receberá uma explicação e deverá corrigir o conteúdo.

Para cada solicitação, serão armazenados somente os metadados autorizados, incluindo:

* usuário;
* empresa e departamento;
* ferramenta e modelo;
* quantidade de tokens de entrada e saída;
* custo estimado;
* latência;
* data e horário;
* sucesso ou erro;
* classificação de risco.

Chaves de API serão mantidas fora do código-fonte.

## Alternativas consideradas

### Integração direta com o primeiro fornecedor

Seria mais rápida inicialmente, mas espalharia dependências específicas pelo sistema.

### Implementar vários provedores no MVP

Demonstraria flexibilidade, mas aumentaria o trabalho de integração e testes sem necessidade imediata.

### Permitir chamadas diretas do frontend ao provedor

Não escolhido porque exporia credenciais e impediria a aplicação das regras de governança.

### Não oferecer gateway no MVP

Reduziria a complexidade, mas impediria a captura controlada de metadados de uso em tempo real.

## Justificativa técnica e de negócio

O padrão de porta e adaptador por meio de `AiProvider` contém a dependência do fornecedor em um único módulo. O Gateway de IA centraliza timeouts, falhas, análise de risco, credenciais e medição, evitando que controllers ou o frontend implementem regras divergentes.

Para o negócio, a decisão oferece governança do uso em tempo real, permite calcular custo e risco e reduz o aprisionamento a um fornecedor, sem ampliar o MVP para múltiplas integrações simultâneas.

## Consequências

### Positivas

* substituição futura do fornecedor;
* possibilidade de adicionar novos provedores;
* controle centralizado das requisições;
* proteção das credenciais;
* padronização dos metadados;
* aplicação consistente das verificações de risco.

### Negativas e trade-offs

* será necessário manter uma abstração comum;
* funcionalidades exclusivas de um fornecedor podem não caber na interface;
* custos e formatos de tokens variam entre modelos;
* falhas externas afetarão a experiência do usuário;
* o gateway se torna um componente crítico da plataforma.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Indisponibilidade do provedor degradar a plataforma | Alto | Timeouts, tratamento de erro, retentativas controladas e mensagens claras ao usuário. |
| Adaptador vazar tipos específicos para o domínio | Médio | Manter modelos internos e mapear formatos somente na infraestrutura. |
| Custos calculados incorretamente entre modelos | Alto | Versionar tabelas de preço, registrar modelo e validar fórmulas. |
| Credencial do provedor ser exposta | Alto | Guardar segredo fora do código e restringir acesso ao backend. |
| Gateway tornar-se gargalo | Médio | Medir latência, volume e falhas e planejar escala quando necessário. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | Define a relação controlada entre a plataforma e o provedor externo de IA. |
| [Containers — C4 Nível 2](../c4/02-container.md) | A API acessa o provedor somente pelo Gateway de IA e por HTTPS/API. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Define Gateway de IA, dependências com Identidade, Organização e Governança e o adaptador `AiProvider`. |

## Critérios de conformidade

* O frontend nunca terá acesso à chave do provedor.
* Controllers não chamarão diretamente o SDK do fornecedor.
* O provedor será acessado por uma interface interna.
* Toda chamada deverá possuir timeout e tratamento de erro.
* O consumo deverá ser registrado mesmo quando a requisição falhar, quando possível.
* O conteúdo integral de prompts e respostas não será persistido por padrão.
* AI Credits serão utilizados para reconhecimento, não para bloquear o acesso à IA.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 26/08/2026 | 0.1 | Rodrigo Neiland | Não registrado | Registro inicial |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Documento padronizado e alinhado ao Gateway do C4 |
