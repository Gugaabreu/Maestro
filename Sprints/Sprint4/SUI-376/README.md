# SUI-376 — perfis descritivos de colaboradores por empresa

## Escopo e proveniência

Este módulo treina K-means em lote sobre as **saídas sintéticas auditadas** da SUI-374 v1.5.0. A fonte é o pacote `Sprints/Sprint4/SUI-374/SUI374_PIPELINE_DADOS_FINAL.zip`, identificado pelo SHA-256 fixado no pipeline. Cada CSV consumido também é conferido contra o SHA-256 e a contagem do `manifest.json`. Identificadores nunca são features nem distâncias numéricas. O modelo não é treinado com dados reais de clientes, não mede produtividade, competência, intenção, eficiência ou gasto individual e não foi validado comercialmente.

A unidade de inferência é `(company_id, employee_id, period)`. `period` é o primeiro dia do mês que encerra uma janela de três meses-calendário completos, conforme SUI-374. O ajuste usa apenas os 713 elegíveis de março de 2026 das empresas de desenvolvimento. As seis empresas de julho de 2026, com 279 elegíveis, ficam reservadas até o preprocessamento, as features, `k` e os centroides estarem congelados. Outros 1.323 registros de população nos dois snapshots mantêm seus estados de inelegibilidade, sem cluster inventado.

O modelo é uma **referência compartilhada apenas para a base sintética**. A identidade e o isolamento de uma empresa são preservados em todas as saídas pela chave composta. A distribuição agregada é suprimida se a empresa tiver menos de 30 elegíveis; isso não é uma garantia estatística ou de anonimização. Qualquer uso com tenants reais exige nova autorização e revisão da estratégia.

## Reprodução

Ambiente verificado: Python 3.14.3 e versões em `requirements.txt`. Em ambiente isolado, instalar as dependências e executar, na raiz do repositório:

```powershell
python -m pip install -r Sprints/Sprint4/SUI-376/requirements.txt
python Sprints/Sprint4/SUI-376/profile_pipeline.py train --source-zip Sprints/Sprint4/SUI-374/SUI374_PIPELINE_DADOS_FINAL.zip --output-dir Sprints/Sprint4/SUI-376/output --analyze-only
python Sprints/Sprint4/SUI-376/profile_pipeline.py train --source-zip Sprints/Sprint4/SUI-374/SUI374_PIPELINE_DADOS_FINAL.zip --output-dir Sprints/Sprint4/SUI-376/output --feature-set intensity_diversity --clusters 2
python -m unittest discover -s Sprints/Sprint4/SUI-376/tests -v
```

Para aplicar **o mesmo modelo congelado** a outro painel já auditado do pacote sintético:

```powershell
python Sprints/Sprint4/SUI-376/profile_pipeline.py score --model-dir Sprints/Sprint4/SUI-376/output --source-zip Sprints/Sprint4/SUI-374/SUI374_PIPELINE_DADOS_FINAL.zip --table-name collaborator_period_features.csv --output-csv Sprints/Sprint4/SUI-376/output/panel_assignments.csv
```

O comando `score` aceita somente tabelas verificadas no manifesto da SUI-374. A função `score_population` permite testar novos registros elegíveis em memória com o mesmo artefato, mas não autoriza dados reais. `joblib` usa serialização pickle: carregar somente o artefato versionado e conferido por hash, nunca arquivos de terceiros.

O modo `--analyze-only` compara os candidatos. A publicação de `sui376-kmeans-1.0.0` aceita apenas `intensity_diversity` com dois grupos, para manter estáveis os significados de `P01` e `P02` usados no contrato. Veja os [casos de referência e os resultados da inferência](CASOS_DE_REFERENCIA.md).

## Experimento e escolha

Foram comparados quatro conjuntos de features e `k=2..5`, com `random_state=42`, 20 inicializações por ajuste, silhouette, tamanho dos grupos, ARI em três sementes adicionais, ARI após reamostragem de 80% do desenvolvimento e associação descritiva com `company_id`. O preprocessamento aplica `log1p` às features não proporcionais e `StandardScaler` ajustado somente no desenvolvimento. Não há imputação silenciosa: um registro elegível com feature ausente interrompe a inferência.

A escolha congelada é `intensity_diversity` com `k=2`: `tokens_per_request_3m`, `distinct_tools_3m` e `success_rate_3m`. `request_count_3m` e `active_days_3m` ficaram como contexto porque tinham correlação de Spearman **0,92** entre si na amostra de desenvolvimento. O grupo `k=3` desse conjunto tinha silhouette maior (0,471), porém um dos três grupos reunia apenas 11 pessoas e sua estabilidade por reamostragem caiu para 0,794. Com `k=2`, silhouette = **0,445**, tamanhos = **462/251**, ARI entre sementes = **1,000**, ARI por reamostragem = **0,965** e ARI após retirar extremos de 1%/99% = **0,989**. A avaliação reservada recebeu **207/72** atribuições; não houve reajuste com ela. Os resultados completos ficam em `output/candidate_report.csv` e `output/validation_report.json`.

| Perfil | Medianas observadas no desenvolvimento | Leitura permitida |
| --- | --- | --- |
| P01 | 1.357 tokens/requisição; 3 ferramentas; sucesso técnico 96,1% | Mais tokens por requisição e menor diversidade de ferramentas em relação à referência sintética. |
| P02 | 433 tokens/requisição; 6 ferramentas; sucesso técnico 95,5% | Menos tokens por requisição e maior diversidade de ferramentas em relação à referência sintética. |

Os nomes e os centroides inversamente transformados estão em `output/profile_descriptions.json`. A proximidade de um centro **não é probabilidade nem confiança**. Perfil não determina automaticamente uma ação ou orçamento.

## Limites observados

O resultado apresenta **efeito de empresa**: NMI entre empresa e cluster no desenvolvimento = 0,242. Os diagnósticos por indústria (0,310), área (0,297), cargo (0,240) e porte (0,101) também mostram composição associada aos grupos; esses números não estabelecem causalidade e NMI de categorias com cardinalidades distintas não deve ser comparado como medida única de viés. Na avaliação, somente C02 contém os dois perfis; as outras cinco empresas reservadas receberam um perfil único. Entre as nove empresas com distribuição agregada publicável, somente C01, C04 e C02 contêm os dois perfis. Isso limita a alegação de personalização por colaborador em todas as empresas. A base sintética demonstra o método e casos dentro da mesma empresa, mas não comprova segmentos comerciais reproduzíveis em empresas reais. O relatório inclui os cortes para revisão; nenhuma dessas categorias entra no cálculo de distância.

A escala é outra limitação material. No desenvolvimento, o mesmo `k=2` com `log1p` sem escala teve ARI **0,842** frente ao modelo escolhido; com `RobustScaler`, ARI **0,036**. O segundo ajuste enfatiza uma combinação diferente de variáveis e muda muitas atribuições. Portanto, a estabilidade entre sementes/amostras vale **somente para o preprocessamento congelado**. O artefato fica marcado como demonstração sintética; a generalização a tenants reais e o valor para recomendações são **inconclusivos**. Não usar os perfis como decisão automática de acesso, orçamento ou capacitação.

Os dados de uso e licença podem ter cobertura parcial, e a SUI-374 documenta viés de sobrevivência por usar o estado atual do vínculo. Faturamento de centro de custo não é gasto individual. O catálogo de ações ainda não foi validado para recomendações automáticas; ver `RECOMMENDATION_HANDOFF.md`.

## Contrato interno de saída para a SUI-377

`output/development_assignments.csv` e `output/evaluation_assignments.csv` mantêm `(company_id, employee_id, period)`, `profile_status`, `usage_evidence_band`, as features selecionadas, `model_version` e `profile_id`. `profile_id` fica vazio para estados diferentes de `ELIGIBLE`. A mesma pessoa pode ter linhas de períodos distintos, sem substituir a anterior. `output/company_distribution.csv` publica contagem e participação por perfil somente para empresas com pelo menos 30 elegíveis; nas demais, os campos numéricos ficam vazios e `sample_decision` registra a supressão.

`output_contract.json` documenta os campos e estados da saída em lote. `output/artifact_manifest.json` registra versão do modelo, algoritmo, features, transformação, semente, versões de bibliotecas e hashes da fonte e do modelo. `output/model.joblib` contém `StandardScaler` e K-means ajustados. `output/profile_descriptions.json` contém nomes descritivos, medianas e centroides. `output/validation_report.json` contém as verificações de seleção, outliers e composição. Não usamos KNN nem outro critério de similaridade nesta entrega. A SUI-377 definirá persistência, DTOs, OpenAPI, autenticação e regras de acesso; este módulo não cria endpoint nem migration.
