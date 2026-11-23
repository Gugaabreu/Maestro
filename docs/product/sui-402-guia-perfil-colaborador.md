# SUI-402 — Perfil de uso como guia do colaborador

## Decisão de produto

O modelo classifica padrões observados de uso. Uma regra explícita do catálogo escolhe uma lição curada; o modelo não escreve recomendações e o perfil não mede competência, produtividade ou qualidade de trabalho. A lição é uma opção de aprendizado, não um diagnóstico de deficiência.

## Mapeamento de perfil para lição

| Perfil publicado | Sinal usado pela regra | Lição do catálogo | Limite da interpretação |
| --- | --- | --- | --- |
| ER — Violoncelo | Pedidos mais longos | ML-P05 — Pedir o formato de saída que você vai usar | O eixo de dias com uso descreve frequência, mas não demonstra uma necessidade de aprendizado específica. |
| EL — Harpa | Pedidos mais longos | ML-P05 — Pedir o formato de saída que você vai usar | Mesmo encaminhamento do ER porque a lição trata da estrutura da resposta, não da frequência de uso. |
| BR — Violino | Pedidos mais curtos | ML-P04 — Dizer o objetivo e o contexto antes de pedir | Ser breve não é erro; a lição é uma técnica opcional para acrescentar contexto quando for útil. |
| BL — Flauta | Pedidos mais curtos | ML-P04 — Dizer o objetivo e o contexto antes de pedir | Mesmo encaminhamento do BR porque o eixo de dias não indica qualidade ou necessidade. |

As técnicas só aparecem se estiverem publicadas no catálogo disponível ao colaborador. A versão atual do mapeamento é `SUI-402-PERFIL-1.0`.

## Comparação, estados e acesso

- Compara o perfil publicado da janela selecionada ao da janela publicada imediatamente anterior. Se algum deles não existir, informa que não há comparação; não transforma ausência em mudança.
- Sem perfil publicado, oferece ML-P04 como orientação geral, desde que a lição esteja no catálogo.
- A página e a rota de guia são pessoais e acessíveis ao papel colaborador. Admin e gestor continuam vendo apenas distribuições agregadas já submetidas à regra de supressão de amostras pequenas.
- Cada sugestão expõe a origem, a versão da regra e a evidência usada. Acesso à lição abre a técnica correspondente no fluxo normal de aprendizado.

## Implementação

- `GET /api/v1/empresas/{empresaId}/perfil-uso/guia?period=YYYY-MM-01`: guia pessoal, comparação e técnicas disponíveis.
- A tela do colaborador mostra a comparação e os encaminhamentos. “Abrir lição” inicia ou retoma a lição selecionada no catálogo.
