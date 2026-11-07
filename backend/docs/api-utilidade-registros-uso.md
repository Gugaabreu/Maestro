# Avaliação de utilidade dos registros de uso

`POST /api/v1/consumos-ia/{usageId}/utilidade` registra uma única avaliação Likert inteira de 1 a 5. Somente o perfil `COLLABORATOR` pode avaliar, e apenas um registro da própria empresa e identidade autenticadas. Empresa e colaborador são derivados do JWT; o cliente não os envia.

O corpo é `{ "nota": 4 }`. Sucesso retorna `201`, `Cache-Control: no-store` e a avaliação criada. Nota inválida retorna `400`; perfil não permitido, `403`; registro inexistente, cross-tenant ou de outro colaborador, `404`; duplicidade, `409`; registro sem sucesso técnico ou com `request_count <= 0`, `422`. Erros seguem `application/problem+json`.

A avaliação é imutável na API: não há `PUT`, `PATCH` ou operação de atualização, e a persistência expõe somente inserção. A chave primária de `ai_usage_feedback` torna a criação concorrente segura. Prompt e resposta não são persistidos nem expostos.

O cliente ou conector que apresentar a resposta precisa conhecer o `usage_id` retornado pelo fluxo de registro de uso. A integração desse cliente está fora do backend desta entrega.
