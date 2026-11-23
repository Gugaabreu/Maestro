# Uso repetitivo e limiar de recorrência

**Task:** SUI-396  
**Versão da regra atual:** `recorrencia-contexto-v1`  
**Status:** proposta técnica; aguardando revisão do PO

## 1. O que o Maestro chama de uso repetitivo

O Maestro observa **chamadas de IA**, não pessoas ou produtividade. Um contexto é a
combinação de **projeto cadastrado + aplicação**, após remover espaços de borda e
normalizar a aplicação para evitar que diferenças de caixa criem grupos artificiais.

A análise ocorre por empresa e por mês-calendário UTC. Entram apenas chamadas que:

1. têm `request_count` positivo;
2. terminaram com sucesso;
3. ocorreram após a aprovação da ferramenta; e
4. pertencem a um departamento autorizado pela política da ferramenta (MET-09).

Ficam fora do agrupamento contextos sem projeto ou aplicação aproveitável, chamadas
com erro, bloqueadas, recusadas ou fora da política. As chamadas sem contexto ainda
aparecem apenas na cobertura total. A contagem não comprova que os usos têm o mesmo
objetivo, entradas ou resultado esperado: essa confirmação continua humana.

## 2. Ponto de equilíbrio proposto

Quando houver preços completos para o contexto, a regra de decisão futura será:

```text
custo médio por chamada =
  (tokens de entrada × preço de entrada por mil
   + tokens de saída × preço de saída por mil) ÷ 1.000

economia estimada por chamada =
  custo médio por chamada × percentual esperado de redução

repetições mínimas = arredondar para cima(
  custo estimado da solução reutilizável ÷ economia estimada por chamada
)
```

O arredondamento é sempre para cima: uma fração não representa uma chamada inteira.
O cálculo estima apenas gasto de IA; não mede horas poupadas, produtividade, qualidade
da entrega ou economia efetivamente realizada.

## 3. Parâmetros e origem

| Parâmetro | Valor vigente/padrão | Origem | Natureza |
| --- | --- | --- | --- |
| Chamadas no contexto | Medido a cada mês | `ai_usage_logs.request_count` elegível | Medido |
| Tokens de entrada e saída por chamada | Medidos a cada mês | `ai_usage_logs.input_tokens` e `output_tokens` | Medido |
| Modelo e preço por mil tokens | Catálogo vigente; pode ser ausente | `ai_models` | Medido/cadastrado |
| Custo médio por chamada | Inconclusivo sem ambos os preços | Fórmula acima | Derivado |
| Custo de criar a solução reutilizável | Obrigatório ao configurar, acima de US$ 0,00 até US$ 1.000.000,00 | Configuração do administrador da empresa | Premissa humana |
| Percentual esperado de redução | Obrigatório ao configurar, entre 1% e 99% | Configuração do administrador da empresa | Premissa humana |
| Piso operacional atual | 10 chamadas sem configuração; teto de 100.000 | `recorrencia-contexto-v2` | Padrão documentado |

Não há dado no projeto que justifique inventar o custo de criação ou o percentual de
redução. Por isso, ambos ficam explicitamente sem valor financeiro padrão até que a
empresa os defina e registre. A configuração futura deverá permitir essa decisão por
empresa e manter o valor humano separado dos dados medidos.

## 4. Resultado da C01

A medição reproduzível de julho/2026 está em
[evidência C01](../operations/evidence/sui-396-c01-recorrencia-2026-07.md).

| Resultado | Valor |
| --- | ---: |
| Chamadas elegíveis | 343.901 |
| Chamadas contextualizadas | 249.291 |
| Contextos completos | 20 |
| Contextos com preço completo | 0 |
| Custo médio por chamada | Inconclusivo |
| Limiar financeiro sugerido | Inconclusivo |

Logo, a C01 **não sustenta um ponto de equilíbrio financeiro** com os dados atuais.
O número 10 continua sendo o piso operacional efetivamente aplicado pela API, mas não
é uma recomendação econômica e não deve ser apresentado como tal.

## 5. Sensibilidade do método

A tabela abaixo é uma simulação condicional, não uma medição da C01. Ela ilustra como
as duas premissas humanas influenciam o resultado quando um contexto tiver custo médio
de US$ 0,03 por chamada com preço completo.

| Cenário | Custo da solução | Redução esperada | Economia por chamada | Repetições mínimas |
| --- | ---: | ---: | ---: | ---: |
| Piloto enxuto | US$ 3,00 | 30% | US$ 0,009 | 334 |
| Referência | US$ 6,00 | 20% | US$ 0,006 | 1.000 |
| Conservador | US$ 12,00 | 10% | US$ 0,003 | 4.000 |

O custo da solução e o percentual de redução movem o limiar de forma direta: dobrar o
custo dobra o limiar; reduzir pela metade a eficácia esperada também dobra o limiar.
Os valores servem apenas para demonstrar a sensibilidade e não são ativados pela API.

## 6. Limites e decisão humana

- A C01 é uma base sintética e demonstra o método, não retorno comercial.
- Preço ausente gera estado inconclusivo; não vira zero nem é substituído por fatura
  agregada.
- O contexto mede frequência técnica, não confirma que a atividade seja a mesma.
- A recomendação resultante convida o administrador a conversar com a equipe; ela não
  cria Skill, projeto, orçamento ou automação.
- A decisão final sobre limiar, investimento e experimento é humana e deve registrar
  custo, redução esperada, período e resultado observado.

## 7. Próxima evolução

A configuração por empresa deve armazenar as duas premissas e um eventual limiar
definido pelo administrador. A precedência proposta é: limiar humano explícito,
limiar derivado quando houver preço completo, ou piso operacional documentado quando a
derivação estiver indisponível. Essa evolução exige contrato, migration, RBAC e testes
próprios; não altera a regra atual nesta task documental.

**Checklist da evolução:** somente quando a configuração estiver implementada, revisar
as linhas de `minimoChamadas`, `DADOS_INSUFICIENTES` e `NENHUMA_OPORTUNIDADE` em
`docs/api/oportunidades-recorrencia.md`. Hoje elas devem continuar com o valor 10,
pois descrevem corretamente o contrato publicado.

## Revisão

| Data | Revisor | Decisão |
| --- | --- | --- |
| Pendente | PO | Pendente |
