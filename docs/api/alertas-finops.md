# Consulta e resolução de alertas FinOps — SUI-347

## Autorização e isolamento

Base: `/api/v1/empresas/{empresaId}/alertas-finops`

- `PLATFORM_ADMIN`: consulta e altera alertas do tenant indicado na URL;
- `MANAGER`: consulta e altera somente alertas originados no departamento que gerencia;
- `COLLABORATOR` e demais perfis: acesso negado com HTTP 403.

O departamento é obtido do vínculo gerencial autenticado. Ele não é aceito como parâmetro do
cliente. O alerta mantém o departamento em que foi gerado, portanto uma transferência posterior
de funcionário ou gerente não muda o escopo do histórico.

## Endpoints

| Método | Caminho | Resultado |
|---|---|---|
| `GET` | `/` | Lista paginada e filtrada (`200`) |
| `GET` | `/{alertaId}` | Detalhe do alerta no escopo autorizado (`200`) |
| `PUT` | `/{alertaId}/resolucao` | Reconhece ou resolve o alerta (`200`) |

As respostas usam `Cache-Control: no-store`.

## Listagem e filtros

Parâmetros opcionais:

- `inicio` e `fim`: instantes ISO-8601 inclusivos aplicados a `ocorridoEm`;
- `categoria`: `MODELO_NAO_AUTORIZADO`, `LIMITE_TOKENS`, `LIMITE_CUSTO` ou `RISCO_BLOQUEADO`;
- `severidade`: `BAIXA`, `MEDIA`, `ALTA` ou `CRITICA`;
- `status`: `ABERTO`, `RECONHECIDO` ou `RESOLVIDO`;
- `page`: página baseada em zero, padrão `0`;
- `size`: quantidade entre 1 e 100, padrão `20`.

A ordenação é determinística por `ocorridoEm` decrescente e, em caso de empate, pelo identificador
do alerta em ordem crescente. A resposta contém `itens`, `pagina`, `tamanho`, `total` e
`totalPaginas`.

## Detalhe

O detalhe contém tenant, departamento, usuário, política, categoria, severidade, status, evidência
segura, ferramenta/modelo, instante da ocorrência, período de vigência da política e os timestamps
e responsáveis pelo reconhecimento e pela resolução. Alertas sem política associada podem não
possuir início e fim de vigência.

A evidência não contém prompt, resposta, JWT, token de autenticação ou chave de API.

## Reconhecimento e resolução

```json
{
  "status": "RESOLVIDO",
  "observacao": "Tratado com a equipe responsável"
}
```

São aceitos somente `RECONHECIDO` e `RESOLVIDO`. Um alerta pode passar diretamente de `ABERTO`
para `RESOLVIDO`; um alerta resolvido não pode voltar para um estado anterior. A operação preserva
`ocorridoEm`, `reconhecidoEm`, `reconhecidoPor`, `resolvidoEm` e `resolvidoPor`, sem apagar o
registro original. Repetir o mesmo estado é idempotente e não substitui seus timestamps.

## Erros

- `400 CONSULTA_ALERTA_INVALIDA`: período, paginação ou transição inválida;
- `403 ACESSO_NEGADO`: perfil ou tenant não autorizado;
- `404 ALERTA_FINOPS_NAO_ENCONTRADO`: alerta inexistente ou fora do departamento gerenciado.
