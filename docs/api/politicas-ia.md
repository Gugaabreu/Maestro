# Políticas e alertas de uso de IA — SUI-291

## Autorização

Os endpoints administrativos exigem Bearer JWT com o papel `PLATFORM_ADMIN`. `MANAGER`,
`COLLABORATOR` e identidades sem autenticação não podem criar, consultar nem alterar
políticas. Toda política é vinculada à empresa indicada na URL.

Base: `/api/v1/empresas/{empresaId}/politicas-ia`

| Método | Caminho | Resultado |
|---|---|---|
| `POST` | `/` | Cria uma política (`201`) |
| `GET` | `/` | Lista as políticas do tenant (`200`) |
| `GET` | `/{politicaId}` | Consulta uma política do tenant (`200`) |
| `PUT` | `/{politicaId}` | Substitui a configuração da política (`200`) |

## Contrato

Campos comuns: `nome`, `tipoRegra`, `inicioVigencia`, `fimVigencia` opcional e `status`
(`ATIVA` ou `INATIVA`). `ferramentaId` e `modeloId` são opcionais, mas devem ser
informados juntos; quando ausentes, a regra vale para todos os modelos do tenant.

Tipos suportados:

- `LIMITE_TOKENS_SAIDA`: exige `maximoTokensSaida` positivo;
- `LIMITE_CUSTO_ESTIMADO_USD`: exige `maximoCustoEstimadoUsd` não negativo;
- `CATEGORIA_RISCO_BLOQUEADA`: exige `categoriaRiscoBloqueada` (`BAIXO`, `MEDIO`,
  `ALTO` ou `CRITICO`).

```json
{
  "nome": "Limite de tokens por chamada",
  "tipoRegra": "LIMITE_TOKENS_SAIDA",
  "ferramentaId": "OPENAI",
  "modeloId": "GPT-4O-MINI",
  "maximoTokensSaida": 2000,
  "inicioVigencia": "2026-09-23T00:00:00Z",
  "fimVigencia": null,
  "status": "ATIVA"
}
```

## Avaliação no Gateway

O Gateway consulta as políticas ativas em cada chamada, sem cache. Regras específicas
de ferramenta/modelo são avaliadas antes das regras gerais. Uma violação é bloqueada
antes do provedor e gera alerta persistido com tenant, usuário, política, instante,
categoria e descrição segura da regra.

O alerta não armazena prompt, resposta, JWT, token ou chave de API. A consulta e a
resolução estão documentadas em [Consulta e resolução de alertas FinOps](alertas-finops.md).

Para custo por chamada, a estimativa usa os preços de entrada e saída do catálogo,
uma aproximação de um token a cada quatro caracteres da entrada e o máximo de tokens
de saída solicitado. Limites orçamentários agregados continuam educativos e não
provocam bloqueio automático.

Erros relevantes: `400 POLITICA_INVALIDA`, `403 ACESSO_NEGADO`,
`403 POLITICA_DE_IA_VIOLADA` e `404 POLITICA_NAO_ENCONTRADA`.
