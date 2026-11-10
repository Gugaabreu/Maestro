# SUI-377 Integração dos perfis de uso de IA

A retrospectiva usa os indicadores observados para mostrar como o colaborador usou IA. A SUI-377 acrescenta um perfil trimestral descritivo, quando há uma inferência publicada. A tela identifica a demonstração sintética e permite escolher o mês final da janela.

## Publicar em homologação

1. Prepare um banco isolado de homologação e aplique as migrations com o backend. No ambiente de desenvolvimento local, use `SPRING_PROFILES_ACTIVE=dev,homologacao` para manter a configuração de datasource do perfil `dev` e habilitar as leituras da demonstração. O perfil `homologacao` deve ficar restrito a esse ambiente.
2. Carregue C01 com o fluxo de carga sintética inicial já existente. A V34 exige a marcação em `demo_tenants` e os vínculos de empresa com colaborador e departamento. A carga falha por inteiro se o cadastro histórico não corresponder às chaves da base.
3. Na raiz do repositório, em um ambiente Python com as dependências de `Sprints/Sprint4/SUI-376/requirements.txt`, gere o SQL em um novo arquivo e execute com o cliente PostgreSQL apontando para o banco de homologação. Use a configuração local do cliente para autenticação.

   ```powershell
   python Sprints/Sprint4/SUI-377/publicar_perfis.py --output .\sui377-c01.sql
   psql -X --dbname sua_base_de_homologacao --file .\sui377-c01.sql
   ```

O script fixa o SHA-256 do modelo homologado e usa `score_bundle` da SUI-376 para conferir o pacote autorizado e inferir sobre o painel. O SQL publica somente C01 em uma transação. Reaplicar a mesma publicação é idempotente. Qualquer mudança nos valores de uma chave e versão já publicadas é recusada, preservando os registros anteriores. Para o BFF abrir na última janela da base de demonstração, a configuração já existente `BFF_DASHBOARD_REFERENCE_DATE=2026-08-01` seleciona julho de 2026 por padrão. O usuário pode escolher outros meses na tela.

## Leitura e escopo

O [OpenAPI](../../../backend/src/main/resources/static/openapi/perfis-ia-v1.yaml) define as duas rotas Spring. O BFF oferece `GET /api/bff/dashboards/{collaborator|manager|company-admin|platform-admin}/ai-profiles`, com `period` opcional e `companyId` obrigatório apenas para `platform-admin`. O Spring confere o JWT e os vínculos, inclusive quando acessado diretamente.

- O colaborador vê a própria inferência. A associação vem de `auth_users(company_id, user_id)` e `employees(company_id, employee_id)`.
- O gestor recebe apenas agregados da sua gerência vigente. O cálculo exige que a atribuição do lote pertença ao departamento e que o cadastro atual ainda vincule a pessoa a ele. Isso evita expor a pessoa após transferência. O departamento do lote é o que consta na base auditada, que não garante um histórico de vigência.
- Admin da empresa e admin da plataforma recebem agregados empresariais. As consultas de plataforma são auditadas. O diagnóstico usa MET-02, MET-05, MET-09 e MET-10 do dashboard atual na mesma janela e preserva seus estados de cobertura.
- A distribuição não identifica pessoas. Coortes com menos de 30 elegíveis são suprimidas. Um zero em um grupo publicável significa que nenhum elegível recebeu aquele perfil.

A janela é UTC, móvel, de três meses completos e rotulada pelo primeiro dia do mês final. Ausência de lote retorna resultado nulo. Registros com histórico insuficiente, sem uso ou com situação do vínculo indeterminada preservam o estado de origem e omitem os valores das características de ML. Os indicadores empresariais permanecem disponíveis quando a distribuição está suprimida ou ausente. `usage_evidence_band` descreve o volume observado e não mede a completude da telemetria. O domínio publica `ConsultarPerfisIaUseCase` como ponto de consumo autorizado para a SUI-315, que fará a ligação ao motor.

## Demonstração com inferência real

Em um banco de homologação recém-preparado, gere dois lotes sucessivos usando somente os meses do painel auditado:

```powershell
python Sprints/Sprint4/SUI-377/publicar_perfis.py --through-period 2026-01-01 --output .\perfis-janeiro.sql
python Sprints/Sprint4/SUI-377/publicar_perfis.py --through-period 2026-02-01 --output .\perfis-fevereiro.sql
```

Publique janeiro e consulte `C01-E0012`. Janeiro deve retornar P01 e fevereiro deve retornar inferência indisponível. Publique fevereiro e consulte novamente. Fevereiro deve retornar P02 e janeiro deve continuar em P01. Outro caso é `C01-E0003`, com histórico insuficiente em junho de 2025 e perfil P01 em setembro. A generalização para tenants reais segue inconclusiva. Usuários fora do pacote auditado recebem inferência indisponível nesta entrega.
