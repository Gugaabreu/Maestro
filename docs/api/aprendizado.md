# API de aprendizado do Maestro

A jornada individual permite ao titular autenticado consultar lições publicadas do seu perfil, receber ofertas contextuais ou solicitar uma técnica do catálogo. O percurso registra teoria, conceito, prática e desafio. A avaliação do desafio usa os critérios determinísticos da rubrica curada e devolve quais foram atendidos. [OpenAPI](../../backend/src/main/resources/static/openapi/aprendizado-v1.yaml)

## Perfis e telas

O mesmo componente do Maestro atende o painel do colaborador, o painel do gestor e o painel do administrador da empresa. A tela enviada precisa corresponder ao papel do titular:

| Papel | Tela | Catálogo | Contexto |
| --- | --- | --- | --- |
| `COLLABORATOR` | `PAINEL_COLABORADOR` | Técnicas do colaborador | Somente `tela` |
| `MANAGER` | `PAINEL_GESTOR` | Técnicas de gestor | `tela`, `from` e `to` |
| `TENANT_ADMIN` | `PAINEL_ADMIN` | Técnicas de administrador | Somente `tela` |

`PLATFORM_ADMIN` não acessa a jornada. A tela divergente do papel devolve `403` com `ACESSO_NEGADO`. A tela desconhecida devolve `400` com `APRENDIZADO_INVALIDO`.

## Operações

O prefixo do backend é `/api/v1/empresas/{empresaId}/aprendizado`. O frontend usa `/api/bff/aprendizado` com os mesmos caminhos abaixo. O BFF aceita somente os métodos e caminhos da tabela, resolve a empresa a partir da sessão, valida o contexto de cada painel e encaminha o Bearer JWT. O backend confere o papel do titular, a empresa e o vínculo ativo da própria pessoa. Respostas de sucesso usam `Cache-Control: no-store`.

| Método e caminho | Entrada | Sucesso |
| --- | --- | --- |
| `GET /ofertas` | Parâmetro opcional `tela` conforme o perfil | `200` com `ofertas` e `catalogo` |
| `POST /ofertas/contextuais` | `{"tela":"PAINEL_COLABORADOR"}` ou `{"tela":"PAINEL_ADMIN"}` | `200` com `ofertas` e `catalogo` |
| `POST /ofertas/contextuais` | `{"tela":"PAINEL_GESTOR","from":"2026-08-01","to":"2026-10-01"}` | `200` com `ofertas` e `catalogo` |
| `POST /ofertas/pedidos` | `{"codigoTecnica":"ML-P02"}` | `200` com o resumo da oferta para a técnica disponível ao perfil |
| `GET /ofertas/{ofertaId}` | UUID retornado na lista ou no pedido | `200` com a lição e o progresso |
| `POST /ofertas/{ofertaId}/passos/{passo}` | `TEORIA`, `CONCEITO`, `PRATICA` ou `DESAFIO` | `204` |
| `POST /ofertas/{ofertaId}/dispensa` | Sem corpo | `204` |
| `POST /ofertas/{ofertaId}/desafio` | Cabeçalho `Idempotency-Key` e corpo `{"texto":"…"}` | `200` com o resultado da avaliação |
| `POST /ofertas/{ofertaId}/utilidade` | `{"nota":4}`, inteiro de 1 a 5 | `204` |

As consultas são somente leitura. O comando contextual verifica sinais autorizados e as regras de oferta do backend. O pedido explícito escolhe uma técnica publicada para o perfil autenticado (`COLLABORATOR`, `MANAGER` ou `TENANT_ADMIN`); não aceita código fora do catálogo do próprio titular. Abrir o detalhe permite ler a lição. Registrar o passo `TEORIA` inicia a oferta.

### Catálogo de eficácia

`GET /api/v1/empresas/{empresaId}/aprendizado/catalogo-eficacia?inicio=AAAA-MM-DD&fim=AAAA-MM-DD`

A rota aceita somente `MANAGER` e `TENANT_ADMIN`. O gestor recebe agregados do departamento gerenciado no momento de cada evento; o admin recebe a empresa. Nas variações exibidas ao gestor, somente consumos de IA registrados no departamento autorizado participam do cálculo, inclusive quando um colaborador muda de departamento. O intervalo é semiaberto (`inicio` inclusivo, `fim` exclusivo) e limitado a 366 dias. Oferta, primeiro início e conclusão são contabilizados pela data do respectivo evento dentro desse intervalo; uma oferta anterior concluída no período participa das medidas de conclusão, enquanto uma conclusão posterior não altera retroativamente o período consultado. A resposta separa alcance, utilidade, desafio e variações por variante imutável de lição (`licaoId`, versão, papel e origem), informa denominadores quando publicáveis e usa `suprimida: true` com valor e denominador nulos abaixo de cinco observações. `demonstracao: true` identifica exclusivamente agregados formados pela fixture sintética. Qualquer subdivisão positiva menor que cinco suprime todo o bloco de alcance. Nenhuma resposta, tentativa ou resultado individual é exposto. Para as pessoas que concluíram no intervalo consultado, cada variação compara o próprio intervalo (`inicio` a `fim`) com o intervalo imediatamente anterior de igual número de dias. `ressalvaCausalidade` declara que a comparação é descritiva.

### Janela do painel de gestor

O painel de gestor exibe um período e envia a mesma janela ao backend. `from` e `to` são o primeiro dia de um mês, `to` é o primeiro dia do mês seguinte ao fim do período, a duração fica entre 1 e 6 meses e o fim não pode estar no futuro. Valores fora dessas regras devolvem `400`. A janela alimenta o gatilho `TELA` do gestor; sem ela, o backend não efetiva ofertas de gestor.

Os gatilhos automáticos por tela são `ML-G01` e `ML-I01` (`TELA`) no painel de gestor e `ML-I02` (`OCORRENCIA`) no painel do administrador da empresa. A `ML-I01` só é ofertada quando o ranking autorizado do departamento tem ao menos um colaborador elegível; ela não expõe posições, nomes ou pontuações na oferta. O painel do colaborador continua usando `ML-P01` para riscos de segurança elegíveis. As lições de interpretação de gráficos já publicadas podem ser solicitadas nos catálogos compatíveis de colaborador, gestor e administrador; veja o [mapa de gráficos](../product/graficos-microlearning.md).

## Respostas e privacidade

O catálogo expõe `codigoTecnica` e `titulo`. O resumo da oferta inclui `ofertaId`, `estado` e `tentativasRestantes`. Os estados são `OFERECIDA`, `INICIADA`, `CONCLUIDA`, `DISPENSADA` e `EXPIRADA`. O detalhe inclui o conteúdo dos quatro passos, `passosVistos`, `duracaoAlvoSegundos`, a origem `CURADA` ou `GERADA` e o trecho de política autorizado quando disponível.

O desafio usa uma chave de idempotência de até 128 caracteres por tentativa, dentro da oferta. Reenvios com a mesma chave devolvem a avaliação já registrada sem gastar outra tentativa. Uma nova tentativa usa outra chave. O texto precisa ter conteúdo e aceita até 50 mil caracteres. No BFF, o corpo JSON completo tem limite de 64 KiB. Use somente dados fictícios nas respostas. O banco guarda um resumo criptográfico da chave de idempotência.

A avaliação devolve `resultado` (`APROVADO` ou `NAO_APROVADO`), `criteriosAtendidos`, `criteriosNaoAtendidos`, `feedback` e `tentativasRestantes`. O backend avalia o texto em memória. A persistência guarda o resultado estruturado, e a API pública mantém a rubrica e a resposta submetida fora dos DTOs. [ADR-007](../architecture/adr/ADR-007-privacidade-dados-ia.md)

## Persistência

O Flyway cria o catálogo e o corpus na V38 e as lições, ofertas, passos, avaliações e notas na V39. A V40 garante uma única versão ativa por código de técnica e uma única oferta aberta por empresa, colaborador, lição e competência mensal em UTC. A V47 ativa os gatilhos globais `ML-G01` (`TELA`) e `ML-I02` (`OCORRENCIA`); a V48 ativa `ML-I01` (`TELA`) no painel de gestor. Todas evitam duplicar regras já existentes. Ofertas encerradas ficam no histórico, inclusive quando a regra autoriza um novo ciclo no mesmo mês. Ofertas explícitas por pedido têm `rule_id` nulo. A tabela de gatilhos guarda regras de oferta automática. Cada publicação aponta para uma versão da técnica e sua rubrica. Ao publicar uma nova versão da técnica, a carga desativa a versão anterior no catálogo e preserva suas lições e ofertas para leitura e avaliação. `CURADA` identifica a lição revisada. `GERADA` requer modelo, identificador de rastreabilidade e instante de geração.

Se a base V39 tiver duas versões ativas do mesmo código, ofertas abertas duplicadas ou regras de gatilho `PEDIDO`, o Flyway interrompe a aplicação da V40. Revise os registros conflitantes antes da migração.

## Erros

| HTTP | Backend |
| --- | --- |
| `400` | `APRENDIZADO_INVALIDO` para dados da operação inválidos |
| `401` | Bearer ausente ou inválido |
| `403` | Papel, tela ou empresa fora do escopo. A aplicação usa `ACESSO_NEGADO` para a negativa de escopo |
| `404` | `RECURSO_NAO_ENCONTRADO` para recurso indisponível no escopo autenticado, inclusive oferta de outro colaborador |
| `409` | `SUBMISSAO_NAO_PERMITIDA` quando a ação é incompatível com o estado da oferta |
| `500` | `ERRO_INTERNO` para falha de gravação inesperada. A transação preserva a tentativa para reenvio. |

## Homologação da jornada

A [fixture da SUI-392](../../scripts/environment/seed-aprendizado-demo.sql) prepara uma conta, uma lição curada de teste e uma ocorrência sintética. Use um banco temporário `sui392_app` ou `sui392_app_final`, com as migrations aplicadas e a conta exclusiva de bootstrap indicada no script. Essa massa é destinada à homologação.

O roteiro configura os dados e as variáveis do teste de navegador. O cenário percorre a oferta contextual, as quatro etapas, uma reprovação, uma aprovação e a nota de utilidade. [Homologação da SUI-392](../operations/sui-392-homologacao-microlearning.md)

Os erros da aplicação seguem Problem Detail com `codigo` e `traceId`. O BFF devolve `{code, message, traceId?}` com mensagens próprias e códigos HTTP correspondentes. As respostas de erro seguem o contrato de autenticação e a lista fechada de operações já aplicada pelo BFF.

## Geração prévia do piloto

`POST /api/v1/admin/aprendizado/geracao` usa o Bearer JWT do **administrador da plataforma** (`PLATFORM_ADMIN`). O comando roda diretamente no backend. O BFF mantém sua lista fechada de operações de colaborador.

```json
{"pares":[{"codigoTecnica":"ML-P01","perfil":"COLLABORATOR"}]}
```

Informe de um a três pares distintos. O piloto admite `ML-P01/COLLABORATOR`, `ML-G01/MANAGER` e `ML-I02/TENANT_ADMIN`. A resposta `200` tem `publicadas` e `reprovadas`. Cada item contém o `par` solicitado e a `situacao`.

| Situação | Significado |
| --- | --- |
| `PUBLICADA` | A variante foi gerada, passou nas verificações automáticas e foi persistida. |
| `JA_PUBLICADA` | A variante da versão ativa já estava publicada. Um novo envio reutiliza o conteúdo e evita nova chamada para esse par. |
| `FONTE_INDISPONIVEL` | O par ficou sem uma lição curada na versão ativa ou a fonte mudou durante a operação. |
| `GERACAO_INDISPONIVEL` | A operação foi interrompida no gateway ou o provedor recusou ou devolveu resultado incompleto. |
| `RESPOSTA_INVALIDA` | O provedor devolveu um resultado fora da estrutura esperada. |
| `FORA_DA_CURADORIA` | A variante falhou em pelo menos uma verificação determinística. |

Uma reprovação preserva a lição curada. Uma falha inesperada pode devolver `500`. Cada publicação é transacional por par e as variantes já publicadas ficam disponíveis para evitar nova geração. Ofertas anteriores preservam a lição original. A resposta administrativa expõe somente os pares e o estado.

A geração consome apenas material curado global e o papel genérico. Usa o gateway no tenant técnico `MAESTRO`, que concentra os metadados de consumo. A rubrica mantém a avaliação do desafio em memória. As variantes de gestor e administrador ficam disponíveis no catálogo persistido para as jornadas dos respectivos cards.

[Procedimento de homologação e estimativa](../operations/sui-391-piloto-geracao-licoes.md)
