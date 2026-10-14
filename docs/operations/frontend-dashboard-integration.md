# Integração dos dashboards do frontend

## Rotas e escopos

| Perfil | Rota consumida pelo frontend | Escopo |
| --- | --- | --- |
| Colaborador | `GET /api/bff/dashboards/collaborator?period=...` | Identidade do próprio usuário derivada do token |
| Gestor | `GET /api/bff/dashboards/manager?period=...` | Departamentos atribuídos, derivados do token |
| Administrador da Empresa | `GET /api/bff/dashboards/company-admin?period=...` | Empresa autenticada, derivada do token |
| Administrador da Plataforma | Fluxo privilegiado ainda não publicado | Não reutiliza a rota de uma empresa; a interface mantém o acesso bloqueado |

O navegador não envia `userId`, `employeeId`, `departmentId` ou `companyId` nas consultas. O bearer token é incluído pelo cliente HTTP compartilhado, e o backend é responsável por aplicar RBAC e isolamento multiempresa.

## Estados da interface

- carregamento durante a consulta;
- resultado disponível, preservando zero válido;
- fonte sem registros (`NO_DATA`) e resultado inconclusivo (`INCONCLUSIVE`) sem fabricar zero;
- filtro inválido para respostas 400/422;
- sessão expirada para 401;
- acesso negado para 403, sem preservar dados anteriores;
- indisponibilidade e erro de rede com opção de nova tentativa.

Não existe modo demonstrativo em execução normal. Valores usados nos testes permanecem restritos às fixtures da suíte automatizada.

## Dependências para homologação ponta a ponta

A interface e o BFF estão preparados para o contrato exercitado pelos testes atuais. A exibição de dados persistidos das dez métricas depende da conclusão da **SUI-356**, que publicará a API oficial de métricas, e da **SUI-357**, que aplicará os quatro escopos de acesso e o fluxo auditado do Administrador da Plataforma. Enquanto as rotas upstream não forem configuradas no BFF, a interface apresenta indisponibilidade e nunca substitui a resposta por dados sintéticos.
