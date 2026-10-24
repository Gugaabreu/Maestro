# Sprint 3 — Homologação E2E de métricas, ausências e perfis

## Propósito e fontes de verdade

Este registro consolida a homologação da S3.9 sem expor credenciais, tokens, e-mails reais ou valores de ambiente. A validação é dividida entre testes automatizados reproduzíveis, reconciliação independente e roteiro de navegador.

| Fonte | Uso na homologação |
| --- | --- |
| SUI-359 — relatório RC8 e pacote de reconciliação | Referência independente de valores, contagens, fontes e limitações das MET-01 a MET-10 |
| `docs/mvp1-metricas-rastreabilidade.md` | Fórmulas, fontes, unidades, limitações e versões vigentes |
| `metricas-v1.yaml` | Contrato HTTP, período, filtros, estados e respostas de erro |
| `AutenticacaoEndpointTests` | Fluxo HTTP autenticado e escopos dos quatro perfis |
| `MetricasControllerTests`, `ConsultarMetricasMvpServiceTests` e `MetricasSegurancaPersistenceTests` | Período, filtros, cálculo, cobertura, zero válido, ausência e inconclusão |
| `frontend/e2e/metrics-profiles.spec.ts` | Roteiro de navegador para os quatro perfis e os cards de métricas |

## Ambiente e dados

- Tenant de demonstração previsto: `C01`.
- Fonte de carga: os 17 CSVs tratados pela CLI administrativa em `docs/operations/carga-inicial-17-csvs.md`.
- A carga exige `PLATFORM_ADMIN`, confirmação explícita e diretório local dos CSVs; não existe endpoint público de importação.
- Sem `inicio` e `fim`, o contrato usa o último mês-calendário completo. Intervalos explícitos usam início inclusivo e fim exclusivo.

## Matriz de homologação automatizada

Os aliases representam usuários efêmeros criados pelos testes. Nenhuma credencial é versionada.

| Cenário | Perfil/alias | Período e filtros | Esperado | Obtido automatizado | Evidência |
| --- | --- | --- | --- | --- | --- |
| Consulta completa | `COLLABORATOR-A` | mensal explícito, sem filtro forjado | HTTP 200; MET-01 a MET-10, versão e metadados; escopo próprio imposto | Aprovado; outro departamento/empresa retorna 403 | `AutenticacaoEndpointTests.metricasAplicamEscopoDoColaboradorEAuditamAdministradorDaPlataforma` |
| Departamento autorizado | `MANAGER-A` | mensal; próprio e divergente | próprio 200; divergente 403 | Aprovado | `AutenticacaoEndpointTests.metricasAplicamEscopoRealDoGestorEDoAdministradorDaEmpresa` |
| Empresa própria | `TENANT_ADMIN-A` | mensal; empresa própria e outra | próprio 200; outra 403 | Aprovado | `AutenticacaoEndpointTests.metricasAplicamEscopoRealDoGestorEDoAdministradorDaEmpresa` |
| Fluxo privilegiado | `PLATFORM_ADMIN-A` | mensal; empresa alvo | consulta permitida e auditada; inexistente negada e auditada | Aprovado | `AutenticacaoEndpointTests.metricasAplicamEscopoDoColaboradorEAuditamAdministradorDaPlataforma` |
| Período padrão | usuário autenticado | sem `inicio`/`fim` | último mês completo, 10 métricas, versão `1.0-rc6`, sem conteúdo sensível | Aprovado | `MetricasControllerTests.consultaComPeriodoPadraoRetornaSomenteResumoSeguroDasMetricasDisponiveis` |
| Intervalo/filtro inválido | usuário autenticado | data parcial, ordem inválida, identificador vazio ou longo | HTTP 400; nenhuma consulta indevida | Aprovado | `MetricasControllerTests` |
| Tentativa cross-user | `COLLABORATOR-A` | `funcionarioId` forjado | HTTP 403 antes do cálculo | Aprovado | `MetricasControllerTests.rejeitaSelecaoDeOutroFuncionarioAntesDeConsultarMetricas` |
| Zero válido | dados controlados | denominador existente e valor zero | `CONCLUSIVO`, `valor = 0` | Aprovado | `ConsultarMetricasMvpServiceTests.mantemCustoTotalValidoENaoFabricaRazoesComDenominadoresFinanceirosNulos` |
| Fonte ausente/denominador zero | dados controlados | sem chamadas ou denominador | `INCONCLUSIVO`, `valor = null`, sem zero fabricado | Aprovado | `ConsultarMetricasMvpServiceTests.naoTransformaDenominadorAusenteEmZero` |
| Cobertura incompleta | dados controlados | tokens/status incompletos | MET-03/MET-04 inconclusivas e cobertura preservada | Aprovado | `ConsultarMetricasMvpServiceTests.naoCalculaTokensOuSucessoComCoberturaParcialDaFonte` |
| Segurança | dados persistidos | escopo e período controlados | MET-09/MET-10 respeitam fonte e denominadores | Aprovado | `MetricasSegurancaPersistenceTests` e `MetricasSegurancaPostgreSqlIT` |

Os valores numéricos por recorte permanecem no relatório RC8 da SUI-359. Esta evidência não os replica para não criar uma segunda fonte manual de verdade; a comparação deve usar o mesmo tenant, período e filtros do relatório.

## Resultado desta execução

- Backend: `mvn clean verify` aprovado com 858 testes, 0 falhas e 0 erros.
- JaCoCo: 92,78% de cobertura de linhas e 90,02% de cobertura de branches; os quality gates foram atendidos.
- Complexidade: esta homologação não adicionou nem alterou código de produção; portanto, não introduziu novos métodos ou construtores no relatório de complexidade.
- Frontend: o Playwright descobriu os cinco cenários previstos em `metrics-profiles.spec.ts` — Admin da Empresa, Admin Geral, Gestor, Colaborador e distinção entre zero válido e ausência.
- A suíte de navegador não foi executada contra C01 porque a estação não possui a URL integrada nem as variáveis externas de autenticação. A descoberta dos cenários não deve ser interpretada como aprovação da execução E2E.

## Roteiro de interface e bloqueio objetivo

O Playwright em `frontend/e2e/metrics-profiles.spec.ts` cobre Admin da Empresa, Admin Geral, Gestor e Colaborador, incluindo período padrão, escopo visual, as dez métricas quando aplicáveis e a diferença entre zero e ausência.

Na estação que produziu este registro, não há diretório local `R_Exportado`, URL E2E nem variáveis `MVP_SMOKE_*` para os quatro perfis. Esses dados não podem ser versionados nem inferidos. Portanto, a execução manual C01 e a comparação numérica contra o relatório RC8 permanecem `PENDING_C01_ENVIRONMENT` até que o ambiente integrado forneça externamente: diretório dos CSVs, banco e ator `PLATFORM_ADMIN`, URL do frontend, aliases/segredos de teste e recorte RC8.

Esse bloqueio não afeta a execução dos testes sanitizados; ele impede declarar homologação manual C01 concluída sem evidência real.

## Reprodução sem segredos

Backend:

```powershell
./mvnw.cmd clean verify
```

Navegador, somente em ambiente integrado com variáveis injetadas externamente:

```powershell
$env:E2E_BASE_URL = 'http://ambiente-integrado'
$env:MVP_SMOKE_DEMO_COMPANY_ID = 'C01'
# Defina os demais MVP_SMOKE_* somente no ambiente de execução.
npm --prefix ../frontend run test:e2e -- e2e/metrics-profiles.spec.ts
```

## Defeitos e aceite

Nenhum defeito impeditivo novo foi identificado nas evidências automatizadas. O bloqueio `PENDING_C01_ENVIRONMENT` deve permanecer visível na SUI-360 até a execução manual C01 e a comparação com o relatório RC8. Não há aceite silencioso desse trecho da homologação.
