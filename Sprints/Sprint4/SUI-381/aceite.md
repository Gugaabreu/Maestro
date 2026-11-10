# Registro de homologação da Sprint 4

| Item | Registro |
| --- | --- |
| Ambiente oficial | Compose local em homologação sintética, banco isolado |
| Representante do PO | Ícaro |
| Data da sessão | A confirmar |
| SHA e pipeline da release | A registrar após congelamento |
| Gravação de contingência | A registrar com arquivo, data e SHA |
| Aceite humano | Pendente de execução e registro |

## Verificação local da candidata

O checkout de referência foi `027ac45516158a14bb9435ac731ba2caf806660e`, com as alterações locais da SUI-381. Esse resultado serve como evidência de pré-release. O SHA final e o resultado do CI devem ser registrados após o commit de release.

| Verificação | Resultado |
| --- | --- |
| `mvn clean verify` | 945 testes, zero falhas e gates atendidos |
| JaCoCo | 93,38% linhas, 90,59% branches, complexidade ciclomática máxima 10 |
| BFF | 47 testes aprovados |
| Frontend | 153 testes aprovados e build concluído |
| Compose isolado | PostgreSQL, backend, BFF e frontend saudáveis |
| Playwright integrado | 4 cenários aprovados no Compose local em 10/11/2026 |

A publicação usou 4.838 atribuições e estados de C01 da SUI-377, o catálogo de julho da SUI-315 e a base de eventos SUI-378 v1.1.0. O Chrome executou a navegação com API e BFF reais. A prova de isolamento retornou 403 em cada sessão administrativa.

## Evidência técnica

Use o [roteiro](roteiro.md) para registrar os resultados com o mesmo SHA da release. Os resultados esperados sobre a base sintética não substituem a execução observada no ambiente oficial.

| Evidência | Resultado observado | Artefato ou referência |
| --- | --- | --- |
| Compose, login e Playwright integrado | 4 cenários aprovados | Candidata local acima, relatório Playwright da execução de 10/11 |
| Perfil e recomendação | C01-E0003 com histórico insuficiente em junho/2025 e P01 em julho/2026. Revisão de uso com evidência SUI-377 | API e painel após mudança de mês |
| Diagnóstico de processos | C01 com 17/20 repetições. C05 com 8/20 repetições e 4 exceções. C09 com três casos, classificação nula e sem proposta | API, painel e base SUI-378 |
| SUI-312 | A validar | Metadados, explicações e evidências por papel |
| SUI-313 | A validar | Checklist de teclado, foco, rótulos, contraste, responsividade e linguagem |
| SUI-380 e CI da release | Verificação local acima. CI da release a registrar | Build e relatórios vinculados ao SHA final |

## Feedback e defeitos

| Cenário | Feedback de Ícaro ou defeito observado | Severidade | Responsável e resolução | Reteste |
| --- | --- | --- | --- | --- |
| A preencher na sessão |  |  |  |  |

Registre a decisão de aceite, a data e os bloqueantes resolvidos após o reteste.
