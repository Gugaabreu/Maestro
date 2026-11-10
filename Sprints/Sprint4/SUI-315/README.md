# SUI-315 Recomendações para a retrospectiva de uso de IA

As regras do catálogo piloto são versionadas como `sui315-piloto-1.0.1`. A inferência vem dos registros publicados pela SUI-377 com o artefato sintético da SUI-376. A API não realiza treinamento nem classificação.

## Catálogo piloto

| Regra | Escopo e elegibilidade | Ação e limite |
| --- | --- | --- |
| `REVISAR_USO_PROPRIO` | Colaborador com perfil elegível e faixa de cinco ou mais requisições no período. | Rever os próprios hábitos com os indicadores observados. |
| `EXPLORAR_CATALOGO_APROVADO` | Mesmo escopo pessoal e existência de ferramenta aprovada para o departamento vigente na data de consulta. | Consultar o catálogo. Nenhum modelo, licença ou fornecedor é indicado. |
| `REVISAR_ADOCAO_AGREGADA` | Gestor ou administrador no agregado publicável da SUI-377, com catálogo aprovado no escopo. | Rever adoção com os grupos autorizados. A evidência contém somente participações agregadas. |
| `REVISAR_FATURAMENTO_SEM_MODELO` | Administrador autorizado, MET-08 conclusiva, cobertura completa dos registros disponíveis e valor positivo. | Rever a atribuição das faturas sem modelo identificado. A ação é determinística e não estima economia. |

O perfil P01 prioriza explorar o catálogo quando as duas ações pessoais são elegíveis. P02 conserva a ordem de referência, que começa pela revisão dos hábitos. Se a política revogar a aprovação, a ação de catálogo deixa de ser exibida. Se a coorte autorizada mudar, a recomendação agregada de ML aguarda nova publicação. A faixa de uso descreve volume e não comprova completude da telemetria.

## Publicação

Prepare a homologação sintética de C01 e publique a janela da [SUI-377](../SUI-377/README.md). Com o backend apontando para esse mesmo banco, execute a rotina operacional de publicação depois da carga.

```powershell
java -jar backend/target/qsoft-ai-governance.jar --spring.profiles.active=dev,homologacao --spring.main.web-application-type=none --finops.alertas.agendamento-habilitado=false --maestro.recommendations.publish=true --maestro.recommendations.period=2026-07-01
```

Aguarde a mensagem `Publicação SUI-315 concluída` antes de encerrar o processo de publicação. A V35 registra publicações imutáveis e seus resultados por escopo. Um lote igual ao último do período não duplica registros. Uma nova versão de evidências pode ser publicada, preservando o histórico anterior no banco. A consulta retorna somente a publicação vigente para o escopo atual. A execução é manual junto ao ciclo da SUI-377.

## Contrato

As rotas Spring e os DTOs estão no [OpenAPI](../../../backend/src/main/resources/static/openapi/recomendacoes-ia-v1.yaml). No BFF, use `GET /api/bff/dashboards/{collaborator|manager|company-admin|platform-admin}/ai-recommendations`. O parâmetro opcional `period` identifica o último mês completo da janela móvel de três meses, em UTC. A seleção `companyId` é exclusiva da rota BFF de plataforma. A MET-08 usa o cálculo oficial `1.0-rc7` e somente faturamento empresarial em USD. Ausência ou insuficiência é explícita. Zero válido não aciona revisão.

Nas sugestões pessoais, a faixa `usage_evidence_band` indica o volume de uso observado. Nas sugestões agregadas publicadas a partir do catálogo `1.0.1`, `eligible_count` informa o tamanho da amostra elegível da SUI-377 no recorte autorizado. A cobertura numérica do objeto `cobertura` corresponde ao faturamento disponível usado na MET-08. Ao ativar uma nova versão do modelo, republique as janelas do piloto. Até a republicação, as sugestões de ML de outra versão ficam indisponíveis e a revisão FinOps continua separada.

## Avaliação da personalização

A publicação grava a ordem de referência em `referenciaSemMl` dentro do snapshot de avaliação. O campo fica no banco e não é enviado aos dashboards. Compare as ordens com as mesmas condições e evidências, como descrito no [handoff](../SUI-376/RECOMMENDATION_HANDOFF.md).

Antes de avaliar utilidade com Guga e PO, fixe os cenários reservados e a resposta aceitável para cada um. Avalie dois colaboradores com perfis diferentes na mesma empresa, contexto de outra empresa com fixture isolada, ausência de histórico, baixa cobertura, política revogada e evidência financeira elegível. Considere indevida qualquer sugestão fora do escopo, fora da política ou apoiada em custo atribuído à pessoa. Registre a adequação de cada saída e se a mudança de prioridade ajudou. Enquanto a revisão de adequação estiver pendente, o ganho de produto permanece inconclusivo.
