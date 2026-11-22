# SUI-391 — plano de implementação, recorte de três variantes

> **Spec:** `docs/product/personalizacao-licoes.md` · **Contexto:** `docs/superpowers/plans/CONTEXTO-IMPLEMENTACAO-MICROLEARNING.md`
> **Data:** 22/11/2026 · **Apresentação:** 24/11/2026
> **Escopo decidido:** gerar variante `GERADA` para **três** pares técnica × perfil, não para os 21.

---

## 1. O recorte

| Técnica | Perfil | Cena |
| --- | --- | --- |
| `ML-P01` | `COLLABORATOR` | Desafio completo ao vivo |
| `ML-G01` | `MANAGER` | Indicador inconclusivo |
| `ML-I02` | `TENANT_ADMIN` | Alerta de orçamento |

As outras 18 combinações seguem só com a linha `CURADA` e aparecem como **conteúdo revisado**. Isso não é lacuna: é a contingência da especificação funcionando à vista.

## 2. Regras que o esquema já impõe

Ler antes de escrever qualquer INSERT:

- `learning_lessons` tem FK composta `(technique_id, corpus_version)` → `learning_techniques`. **A linha `GERADA` carrega o mesmo `technique_id` e o mesmo `corpus_version` da técnica ativa** de onde ela derivou. Não invente versão.
- Único em `(technique_id, role, origin, corpus_version)`. Uma `GERADA` por técnica, perfil e versão de corpus. Regerar na mesma versão **substitui** a linha; não cria segunda.
- `CHECK` de procedência: `GERADA` exige `model`, `trace_id` e `generated_at` preenchidos e não vazios. `CURADA` exige os três nulos. O banco recusa variante sem procedência.
- A técnica ativa é a que satisfaz `UNIQUE (code) WHERE active`. Gere a partir dela, nunca de uma versão desativada.

## 3. Tarefas

### T1 — Provisionamento do tenant de plataforma

Nova migration SQL. Sem ela nada roda: o gateway consulta o catálogo da empresa antes de qualquer chamada externa e recusa modelo não autorizado **antes** de sair para o provedor.

- Linha em `companies` para `MAESTRO`.
- Usuário técnico vinculado.
- Entrada em `authorized_ai_models`: OpenAI + `gpt-4o-mini`, status `AUTORIZADO`.
- **Sem** linha em `ai_budgets`. **Sem** política `LIMITE_CUSTO_ESTIMADO_USD` ou `LIMITE_TOKENS_SAIDA` restritiva para esse tenant.

Teste: a migration cria os três registros; `MAESTRO` não é uma das 18 empresas sintéticas.

### T2 — Porta e adapter de geração

- `application/spi/GeradorLicao.java` — `gerar(Tecnica, String perfil, MaterialCurado) : LicaoGerada`.
- `infrastructure/geracao/GeradorLicaoGatewayIa.java` — monta `SolicitacaoIa` e chama `GerarRespostaIaUseCase`.

`ContextoUsoIa` usa `tenantId = MAESTRO` e o usuário técnico, lidos de propriedade de configuração. **Nunca** uma empresa de negócio.

A carga enviada ao provedor é a lista fechada da seção 3 da especificação: perfil genérico, código da técnica, conteúdo curado, marcadores obrigatórios e termos-chave, prompt pedagógico. Nada de empresa, departamento, pessoa ou valor de indicador.

### T3 — `ConformidadeLicao`

Função pura em `application/internal`. Três camadas, todas determinísticas:

1. **Estrutura** — quatro blocos presentes e não vazios, cada um dentro da faixa de tamanho da técnica.
2. **Rubrica preservada** — todos os `marcadoresObrigatorios` e `termosChave` da rubrica continuam presentes; os marcadores obrigatoriamente no enunciado do desafio.
3. **Nenhum número novo** — nenhum dígito ou percentual que não exista na lição de origem.

Qualquer uma falhando, a variante não é publicada e a `CURADA` permanece.

Mantenha função pura e sem dependência de Spring: é o jeito de cobrir todos os ramos sem puxar complexidade para o serviço.

### T4 — Caso de uso e rota

- `GerarLicoesUseCase.gerar(List<ParTecnicaPerfil>) : ResultadoGeracao`, com `publicadas` e `reprovadas` com motivo.
- `POST /aprendizado/geracao`, restrita a `PLATFORM_ADMIN`.
- Falha do provedor não deixa variante parcial persistida.

### T5 — Seleção da variante na leitura

**No SQL, não no serviço.** O `JornadaAprendizadoService` está em 17,5 KB e o módulo já marca complexidade 9 de um teto de 10.

```sql
ORDER BY CASE origin WHEN 'GERADA' THEN 0 ELSE 1 END
LIMIT 1
```

Na consulta que o `AprendizadoJdbcRepository` já usa para buscar a lição da oferta. O serviço não ganha um galho.

A resposta da API passa a trazer a origem, para a interface exibir **conteúdo adaptado** ou **conteúdo revisado**. Atualize `aprendizado-v1.yaml` e `docs/api/aprendizado.md`.

### T6 — Testes com provedor simulado

Nenhum teste consome crédito. Cobrir:

- Carga enviada contém apenas os itens da lista fechada.
- Cada camada da T3 reprovando isoladamente.
- Contingência: `RECUSADA`, `INCOMPLETA`, `LIMITE`, `TEMPO_ESGOTADO`, `INDISPONIVEL`, `CIRCUITO_ABERTO`, `RESPOSTA_INVALIDA`, política violada e modelo não autorizado — todos resultando em lição curada.
- Atribuição ao tenant `MAESTRO`; nenhum tenant de negócio recebe metadado da geração.
- Variante reprovada não é persistida.
- Leitura prefere `GERADA` quando existe e cai na `CURADA` quando não existe.

Escreva os testes junto com o código. A cobertura de branches está em 90,77% contra teto de 90% — módulo novo entrando sem teste derruba o agregado.

### T7 — Execução real e evidência

Antes de rodar, confirmar nesta ordem:

1. Credencial presente e válida.
2. Saldo disponível na conta.
3. Saldo na **mesma organização** da chave em uso.
4. `gpt-4o-mini` com status `AUTORIZADO` no catálogo do tenant `MAESTRO`.
5. Nenhuma política de custo ou tokens do `MAESTRO` abaixo do necessário.

Os itens 4 e 5 bloqueiam antes do provedor e não parecem erro de rede. Conferir primeiro evita caçar problema de conexão que não existe.

Gere as três variantes, registre a evidência no padrão da homologação da SUI-392 — commit base, resultado, tokens, custo e `traceId` — em `docs/operations/`.

### T8 — Custo documentado

Reutilize o estimador vigente: preços do catálogo de modelos, um token a cada quatro caracteres da entrada, mais o máximo de tokens de saída solicitado.

Documente duas contas:

- **Campanha desta demonstração:** custo por lição × 3, com o preço lido do catálogo na data e o custo real confrontado com o metadado que o gateway persistiu.
- **Projeção da fase 2:** custo por lição × ofertas personalizadas por mês. Com a cota de duas ofertas por pessoa por semana, o teto é 8 por pessoa por mês; para N pessoas ativas, pior caso `N × 8`.

Se `precoEntradaDisponivel` ou `precoSaidaDisponivel` for falso, a estimativa é **inconclusiva** e nunca aparece como zero.

### T9 — Configuração por empresa — primeiro corte

Tabela com `personalizacao_ativa`, `teto_mensal_usd` e `consumo_mensal_usd`, carregada inativa, mais um teste. Atende o critério de aceite por especificação.

**Na fase 1 não tem efeito em runtime** — a geração é offline e por técnica × perfil, então não há consumo por empresa para limitar. É o que eu deixaria para depois se o tempo apertar.

## 4. Ordem

T1 → T2 → T3 → T4 → T6 → T5 → T7 → T8 → T9

A T5 vem depois dos testes porque é a única que mexe em código que hoje passa nos gates. A T9 é opcional.

## 5. Revisão do texto gerado

A DoD da SUI-391 não exige revisão humana — essa era da SUI-390. Mas as três variantes vão para o telão. Alguém da equipe que não seja o autor do corpus lê os três textos antes de terça. São dez minutos e é a diferença entre confiar e torcer.
