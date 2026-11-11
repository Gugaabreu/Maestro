# SUI-384 — Coesão da importação e do registro de consumo

[Card SUI-384](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-384) · [Curadoria SUI-382](../SUI-382/README.md) · [Extrações anteriores de hotspots](../../../docs/architecture/solid-hotspots-s3-16.md)

## Decisão

Manter `FluxoImportacaoService` como coordenador do ciclo do lote e `RegistrarConsumoIaService` como implementação das portas de validação e gravação. A SUI-368 já extraiu a idempotência. Nesta revisão, a divisão adicional acrescentaria fronteiras ao mesmo ciclo de estados. A confirmação, a gravação do consumo e a atualização do histórico participam da mesma transação. [Fluxo de importação](../../../backend/src/main/java/espm/qsoftaigovernance/ingestao/application/internal/FluxoImportacaoService.java) · [Idempotência](../../../backend/src/main/java/espm/qsoftaigovernance/ingestao/application/internal/ControleIdempotenciaImportacao.java) · [Registro de consumo](../../../backend/src/main/java/espm/qsoftaigovernance/governanca/application/internal/RegistrarConsumoIaService.java)

| Responsabilidade | Dependências e motivo de mudança |
| --- | --- |
| Análise e staging | `analisar` valida o upload, chama `ArquivoCsvParser`, verifica referências dos registros válidos em lote e persiste o resultado. Mudanças de formato pertencem ao parser. Limites do upload e estado do lote pertencem à orquestração. |
| Deduplicação e versões | `ControleIdempotenciaImportacao` coordena o lote canônico, a versão anterior e a resolução da disputa pela chave. A chave usa empresa, tipo, versão do esquema e hash. O PostgreSQL resolve o conflito de inserção com `ON CONFLICT ... DO NOTHING`, e o reprocessamento bloqueia o lote anterior com `FOR UPDATE`. |
| Preview | `consultarPreview` valida paginação e lê as linhas armazenadas por empresa e lote, em transação de leitura. Seu motivo de mudança é a apresentação paginada dos resultados da validação. |
| Confirmação | `confirmar` exige lote `PRONTO` e arquivo `AI_USAGE_LOGS`. A atualização compara empresa, lote e estado esperado. Em seguida, o serviço grava as linhas válidas por `RegistrarConsumoIaUseCase` e atualiza o histórico. Conflito de consumo durante a confirmação reverte a mudança de estado e a carga parcial. |
| Cancelamento | `cancelar` usa o estado esperado para impedir que uma transição concorrente sobrescreva outra. A operação atualiza lote e histórico na mesma transação, sem invocar a gravação de consumo. |
| Consulta e histórico | `consultar` e `consultarHistorico` leem lotes no escopo da empresa. Tentativas e relatório são consultados pelo `HistoricoImportacaoUseCase`. |
| Registro e validação | `RegistrarConsumoIaService` constrói o mesmo `RegistroConsumoIa` em `validarComando` para as duas portas. `CsvMvpParser` usa `ValidarConsumoIaUseCase` na análise. `registrar` valida antes de chamar `RegistroConsumoIaRepository`. O tratamento de comando inválido fica restrito à construção do domínio, preservando a classificação de falhas de persistência. |

Os contratos vigentes são o [OpenAPI de importações](../../../docs/api/importacoes.openapi.yaml) e a [API de consumo](../../../docs/api/consumos-ia.md). `ImportacaoController` adapta o contrato por `ImportacaoHttpDto`, valida o acesso por `EscopoEmpresaUseCase` e obtém o usuário da autenticação. `JwtSecurityConfiguration` define os papéis autorizados em cada rota. O histórico exige transação ativa para concluir ou atualizar o lote. As migrations V15, V16, V18 e V19 sustentam os tipos de arquivo, a idempotência, a integridade do histórico e o vínculo dos lotes com a empresa.

As responsabilidades e dependências comparadas são as mesmas da base. A dívida aceita é a coordenação de várias etapas do mesmo lote numa fachada. Vale reavaliar a separação se uma etapa adquirir regra de negócio ou ciclo de evolução independente.

## Evidências de comportamento

| Cenário | Evidência existente reexecutada |
| --- | --- |
| Sucesso, preview, carga final e histórico | `ImportacaoEndpointTests.uploadPreviewConfirmacaoResultadoEHistoricoPreservamOLoteValidado` |
| Lote inválido ou não confirmável | `linhaInvalidaMantemArquivoNoStagingSemCargaParcialNoDestino` e `loteComErroPermaneceNoStagingENaoExpoeConteudoNoErroHttp` |
| Reenvio e nova versão | `reenvioDoMesmoArquivoCriaTentativaRastreavelSemDuplicarStagingOuCargaFinal` e `arquivoCorrigidoCriaNovaVersaoVinculadaEPodeSerConfirmado` |
| Conflito e rollback da confirmação | `conflitoDuranteConfirmacaoReverteTodaACargaEMantemLotePronto` insere a chave conflitante depois do staging. A confirmação responde 409, a primeira linha é revertida, o registro concorrente permanece e o lote volta a `PRONTO`. |
| Falha ao concluir o histórico do upload | `falhaAoConcluirHistoricoDesfazPersistenciaDoLote` confirma a reversão do lote e de suas linhas quando falta a tentativa correspondente. |
| Cancelamento e isolamento | `cancelamentoNaoPersisteCargaFinal`, `cancelamentoRejeitaEstadosFinaisEConcorrencia`, `tenantNaoAcessaLoteDeOutraEmpresa` e `historicoNaoAceitaUsuarioOuLoteDeOutroTenantNoBanco`. |
| Validação de consumo e erro de persistência | `ConsumoIaServiceTests`, incluindo `naoConverteErroDoRepositorioEmValidacaoDeConsumo`, e as suítes HTTP de consumo. |

`ImportacaoPostgreSqlIT` herda os cenários HTTP de importação. O reenvio idempotente é verificado com requisições sucessivas. A disputa de dois uploads simultâneos foi avaliada pelo SQL e pelas constraints. O teste de cancelamento caracteriza, com um dublê do repositório, a recusa de uma transição que perdeu a disputa. [Cenários HTTP](../../../backend/src/test/java/espm/qsoftaigovernance/ingestao/ImportacaoEndpointTests.java)

## Baseline e reprodução

SHA medido `b29cf84b4754b5528b52a6f5cec367aa9add880d` em 11/11/2026. A execução usou Windows 11, Java 25.0.4, Maven 3.9.12 e PostgreSQL 16.14 temporário em loopback. O código do backend, a configuração Maven e o pipeline são iguais aos do commit `22350f8` da SUI-383.

No diretório `backend`, rode o Maven completo. Com as classes de teste compiladas, configure `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `SCHEMA_TEST_DB_URL` e `AUTH_JWT_SECRET` para um banco isolado e rode o recorte PostgreSQL. [Configuração do workflow](../../../.github/workflows/database-integration.yml)

```powershell
mvn -B -ntp clean verify
mvn -B -ntp -Ppostgres-integration "-Dit.test=ImportacaoPostgreSqlIT,ConsumoIaPostgreSqlIT,ConsumoIaEndpointPostgreSqlIT" failsafe:integration-test failsafe:verify
```

| Verificação | Resultado |
| --- | --- |
| Maven completo | 947 testes aprovados, com zero falhas, erros ou ignorados |
| PostgreSQL, recorte de importação e consumo | 157 aprovados, incluindo 25 de importação e 132 de consumo |
| Linhas JaCoCo | 6.587/7.115 (92,58%), limite mínimo 86% |
| Branches JaCoCo | 2.685/2.981 (90,07%), limite mínimo 90% |
| Maior complexidade por método ou construtor | 10, limite 10 |

O Maven completo inclui 25 testes HTTP de importação, 7 testes de `FluxoImportacaoServiceBranchTests`, 20 de `ConsumoIaServiceTests` e 130 testes HTTP de consumo. A suíte PostgreSQL foi medida separadamente. O JaCoCo da suíte padrão coincide com o da SUI-383, inclusive o SHA-256 do XML após remover o identificador de sessão.

| Classe | Linhas cobertas | Branches cobertos | Maior complexidade |
| --- | ---: | ---: | ---: |
| `FluxoImportacaoService` | 121/125 | 64/66 | 7 |
| `RegistrarConsumoIaService` | 27/27 | 2/2 | 2 |
| `ControleIdempotenciaImportacao` | 33/39 | 15/18 | 5 |

O [pacote de evidências](evidencias.zip) contém o XML JaCoCo e os trechos de log com os comandos, o SHA e os resultados. SHA-256 do XML distribuído `841B3555FB32AD4EC1DD82CC5305013EF92E783D704794CB5A5F23FFACF6D4BA`.

Os gates locais passaram. A revisão humana da decisão e o delta do Jenkins ficam para o PR.
