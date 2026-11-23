# SUI-399 — cenários sintéticos de recorrência na C01

**Empresa:** C01, tenant de demonstração sintética do MAESTRO  
**Período:** novembro de 2026, com registros até dia 23 (UTC)  
**Gerador:** `scripts/environment/generate_sui399_recurrence_demo.py`  
**Seed fixa:** `399`

## Cenários

Cada cenário cria um projeto de demonstração, registros de uso permitidos e bem-sucedidos e um aplicativo associado. Cada registro representa uma chamada (`request_count = 1`). O agente agrupa pela combinação de projeto e aplicativo e soma as chamadas do mês.

| Cenário demonstrativo | Departamento | Aplicativo/ferramenta | Modelo | Chamadas | Limite 10 | Limite 15 |
| --- | --- | --- | --- | ---: | --- | --- |
| Resumo de reuniões e decisões | Produto | Microsoft 365 Copilot | `gpt-4o-m365` | 8 | Abaixo | Abaixo |
| Revisão de pull requests | Engenharia de Software | GitHub Copilot | `copilot-codex` | 10 | Atinge | Abaixo |
| Relatório mensal de indicadores | Dados e Analytics | OpenAI API | `gpt-4o-mini` | 14 | Acima | Abaixo |
| Rascunho de casos de teste | Qualidade (QA) | Tabnine | `tabnine-base` | 15 | Acima | Atinge |
| Classificação inicial de solicitações | Suporte ao Cliente | Claude for Work | `claude-sonnet-4` | 19 | Acima | Acima |

Assim, o limite padrão de 10 ativa quatro dos cinco cenários; uma simulação com 15 ativa dois. O gerador não altera o limite salvo na empresa: a simulação da tela aceita outro candidato sem persistir a mudança.

## Origem, interpretação e limites

C01 já está registrada em `demo_tenants` como empresa de demonstração. Os projetos e chamadas desta fixture usam o namespace `DEMO-SUI399`, e os nomes dos projetos começam com `DEMO-SUI399:`. A tela identifica a C01 como demonstração sintética e mostra o nome do cenário apenas para esses projetos marcados. Projetos de empresas normais continuam ocultos pela API.

Os rótulos dos cenários são hipóteses criadas para a apresentação, não tarefas inferidas pelo modelo. A regra mede frequência de chamadas bem-sucedidas e permitidas no mesmo projeto e aplicativo. Ela não lê prompts, não verifica se duas chamadas tinham o mesmo objetivo e não prova ganho de produtividade ou economia. O administrador deve confirmar com a equipe se o grupo corresponde à mesma atividade antes de propor uma solução.

Os registros usam colaboradores, departamentos, ferramentas e modelos existentes na C01; as ferramentas estão aprovadas para os departamentos nas datas de novembro de 2026. O script não altera CSVs, a configuração do limiar nem dados de outras empresas. Como as métricas são calculadas a partir de `ai_usage_logs`, elas passam a refletir as 66 chamadas sintéticas após a carga; o gerador não grava snapshots de métricas diretamente.

Os preços dos modelos para essa massa não são completos. Ela permite demonstrar contagens e limiares, mas não sustenta uma simulação financeira; o sistema deve manter o cálculo econômico indisponível enquanto faltarem preços.

## Aplicação e repetição

Com o PostgreSQL do Compose ativo, execute na raiz do repositório:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\environment\Apply-Sui399RecurrenceDemo.ps1
```

O SQL é gerado novamente com a seed fixa e aplicado em uma transação. A repetição remove e recria somente os registros do namespace `DEMO-SUI399` da C01; os projetos reservados para a fixture são atualizados de forma idempotente. Pré-condições, vínculos aprovados, volumes por cenário e reconciliação da própria fixture são conferidos antes do `COMMIT`.

Para conferir a demonstração, abra Recomendações do Agente com a conta administradora da C01, selecione novembro/2026 e compare o limite padrão com 15 em **Simular outro limiar**. Novembro não tinha chamadas elegíveis na C01 antes desta fixture; por isso, essa janela mostra os cinco cenários SUI-399 isoladamente.
