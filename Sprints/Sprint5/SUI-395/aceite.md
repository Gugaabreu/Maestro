# SUI-395 · Homologação das recomendações administrativas

A interface validada corresponde a `a4a3005b7d0534714141c6085d90c2e96efb566c`. Esse SHA contém a integração publicada no PR #124 (`2f9cf9b3`). A confirmação de 16/11/2026 inclui o diagnóstico de processos no escopo do aceite como demonstração com dados sintéticos. A decisão final de aceite deve ser registrada pelo PO.

## Reprodução

1. Use o [Compose de homologação da SUI-381](../../Sprint4/SUI-381/README.md), com PostgreSQL isolado e a carga sintética da C01. Prepare as contas de homologação da SUI-381 e a chave HMAC de recorrência no arquivo local de ambiente. Publique os perfis e as recomendações de julho de 2026 para executar também a regressão do colaborador da SUI-381.
2. No backend, execute `mvn clean verify`. No BFF, execute `npm test`. No frontend, execute `npm ci`, `npm test` e `npm run build`.
3. No frontend, aponte `E2E_BASE_URL` para o Compose e defina `SUI381_TEST_PASSWORD` com a senha temporária do bootstrap. Execute `npm run test:e2e -- sui395-admin.spec.ts sui381-integrated.spec.ts`. Use o Chromium do Playwright ou um Chrome local configurado com `channel: 'chrome'`.
4. Use a conta de admin sintético da C01. A recorrência consulta julho de 2026 para o histórico da demonstração e maio de 2025 para o estado sem evidência. O diagnóstico identificado na tela lê a base independente da SUI-378, com cenários em C01, C05 e C09.

O período, a classificação, o limiar de 10 chamadas da `recorrencia-contexto-v1` e os campos de lista e detalhe seguem o [contrato vigente](../../../docs/api/oportunidades-recorrencia.md). A contagem mede a frequência registrada no histórico. Uma avaliação de economia ou produtividade exige medição própria.

## Execução de 16/11/2026

Ambiente local `maestro-sui395-aceite`, com Compose, banco `maestro_sui381_395`, backend e BFF reais e Chrome em modo headless. A base era sintética. A carga registrou `SUCCESS` para a C01 com 17 arquivos e 99.604 registros de uso importados.

| Verificação | Resultado |
| --- | --- |
| Backend `mvn clean verify` | 962 aprovados e gates JaCoCo atendidos |
| JaCoCo | 93,32% de linhas (6.902/7.396), 90,58% de branches (2.780/3.069) e complexidade ciclomática máxima 10 |
| BFF | 50 aprovados |
| Frontend | 159 aprovados, build concluído |
| Playwright | 6 aprovados, zero falhas, descartes ou retentativas |

| Cenário | Resultado observado |
| --- | --- |
| Admin C01, ações por indicador em julho/2026 | MET-01 mostrou 372.716 chamadas e orientou comparar o uso por área. MET-05 registrou US$ 16.316,296 no retorno e orientou conferir o custo. MET-10 apresentou zero válido e indicou manter o monitoramento de segurança. |
| Admin C01, recorrência em julho/2026 | 20 oportunidades. A cobertura mostrou 249.291 chamadas com projeto e aplicativo entre 343.901 chamadas elegíveis. O detalhe confirmou a contagem, a fonte, a versão `recorrencia-contexto-v1` e a sugestão de validar a tarefa com a equipe antes de testar padronização. |
| Admin C01, maio/2025 e acesso cruzado | A lista retornou `DADOS_INSUFICIENTES`, com zero chamadas elegíveis, zero contextualizadas e sem proposta. A listagem e o detalhe de recorrência em C05 retornaram `403` com a sessão de C01. |
| Diagnóstico sintético SUI-379 | C01 apresentou 17 de 20 casos com repetição. C05 apresentou 8 de 20 com repetição e 4 encaminhamentos a especialista. C09 se absteve com três casos. O cenário verificou as decisões de avaliação e rejeição em sessão e o bloqueio entre empresas. |
| Regressão do colaborador C01 | O painel mostrou histórico insuficiente em junho/2025 e perfil P01 com recomendação de revisão de uso em julho/2026. |

Os testes de componente cobrem também a distinção entre zero, ausência e indicador inconclusivo, a lista sem oportunidade apesar de amostra suficiente e a falha de consulta.

## Carga limpa repetida em 17/11/2026

Com a correção do importador presente no commit `4082e49`, a carga foi repetida em Compose com PostgreSQL isolado e os 17 CSVs originais de `backend/R_Exportado`, sem adaptação dos arquivos. O relatório registrou `SUCCESS` para a C01, com 99.604 registros de uso importados e zero rejeições. A validação de 16/11 permanece vinculada à candidata e à adaptação descrita naquela execução.

O backend foi verificado com `mvn clean verify`: 963 testes aprovados, 93,32% de linhas, 90,62% de branches e complexidade máxima 10. Os seis cenários Playwright da tabela acima foram executados em 16/11 no SHA indicado e continuam como evidência daquela candidata.

## Pendências

- Executar testes de ponta a ponta das ações da MET-07 e da MET-09.
- Registrar quem confirmou a inclusão do diagnóstico sintético no escopo do aceite em 16/11.
- Registrar o aceite humano final e vincular a evidência à revisão no Jira.
