# SUI-401 — republicar perfis da C01 em uma nova janela

Este fluxo usa o modelo ativo `sui376-eixos-2.0.0`: **ER, EL, BR e BL**, com
`tokens_per_request_3m` e `active_days_3m`. Ele não retreina o classificador.
Recalcula os cortes por empresa e período conforme a regra homologada (corte da
coorte com 30 ou mais elegíveis; abaixo disso, corte de referência), cria um
snapshot aditivo e preserva os períodos anteriores.

## Gerar o painel da janela

1. Confirme que os dados em `ai_usage_logs` são a carga sintética C01 e que os
   três meses completos estão cobertos. A ausência de logs, sozinha, **não prova
   cobertura completa**.
2. Exporte o painel com um mês final completo. Exemplo: para outubro de 2026, a
   janela vai de 1º de agosto a 31 de outubro. O exemplo abaixo grava o CSV no
   container e o copia sem passar por redirecionamento textual do PowerShell.

   ```powershell
   docker compose --env-file backend/.env cp Sprints/Sprint5/SUI-401/exportar_painel_c01.sql postgres:/tmp/sui401-export.sql
   docker compose --env-file backend/.env exec -T postgres sh -c 'psql -X -q -v period=2026-10-01 -o /tmp/painel-c01-2026-10.csv -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/sui401-export.sql'
   docker compose --env-file backend/.env cp postgres:/tmp/painel-c01-2026-10.csv .\painel-c01-2026-10.csv
   ```

3. Registre a origem e confirme explicitamente que a janela sintética está
   completa. Isso gera o hash do CSV; se o arquivo mudar, a inferência falha.

   ```powershell
   python Sprints/Sprint5/SUI-401/registrar_procedencia_painel.py `
     --panel-csv .\painel-c01-2026-10.csv `
     --period 2026-10-01 `
     --source-description "Carga sintética C01 de agosto a outubro de 2026" `
     --confirm-complete-synthetic-window `
     --output .\procedencia-c01-2026-10.json
   ```

O exportador mantém todos os colaboradores da C01: pessoas inelegíveis ficam
com seu estado e sem perfil. Colaboradores ativos admitidos depois do início
da janela ficam como `INSUFFICIENT_HISTORY`; inativos sem data efetiva ficam
como `EMPLOYMENT_STATUS_UNDATED`; ativos com janela completa e sem chamadas
ficam como `NO_OBSERVED_USAGE`. Os elegíveis recebem perfil.

## Inferir e publicar

Execute a partir da raiz do repositório, com o ambiente Python que contém as
dependências de `Sprints/Sprint4/SUI-376/requirements.txt`:

```powershell
python Sprints/Sprint4/SUI-376/profile_pipeline.py score-axes-refresh `
  --model-dir Sprints/Sprint4/SUI-376/output `
  --panel-csv .\painel-c01-2026-10.csv `
  --provenance-json .\procedencia-c01-2026-10.json `
  --output-dir .\sui401-c01-2026-10

python Sprints/Sprint4/SUI-377/publicar_perfis_eixos.py `
  --refresh-dir .\sui401-c01-2026-10 `
  --output .\publicar-sui401-c01-2026-10.sql

docker compose --env-file backend/.env cp .\publicar-sui401-c01-2026-10.sql postgres:/tmp/sui401-publish.sql
docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/sui401-publish.sql'
```

Confira `axes_assignments.csv`, `axes_cuts.csv` e `refresh_manifest.json` antes
de aplicar o SQL. A publicação é transacional e idempotente. Ela recusa alterar
uma atribuição ou corte já publicado com a mesma chave e versão, mas insere o
novo período. Não existe sobrescrita silenciosa.

## Restrições desta entrega

- Escopo exclusivo de demonstração sintética da empresa C01.
- A inferência aceita uma única janela, um único mês final e chaves únicas.
- O painel precisa cobrir uma janela de três meses completos e ter procedência
  identificada por hash.
- O `--confirm-complete-synthetic-window` é uma confirmação operacional do
  responsável pela carga; não é atestado automático nem assinatura criptográfica.
- Esta rotina não lê prompts, não cria novos perfis e não muda as variáveis nem
  a metodologia. Uma troca de classificação entre períodos é possível porque
  os cortes são calculados por coorte e período.
- Na fixture de demonstração, o sufixo do ID é usado apenas pelo gerador para
  distribuir padrões sintéticos de forma determinística; o ID não é exportado
  como feature nem usado pelo classificador.
- O demonstrador SUI-399 de novembro de 2026 não pode ser usado para um período
  de três meses completo em 23/11/2026. Use apenas janela concluída e coberta.

## Validação local

```powershell
python -m unittest discover -s Sprints/Sprint5/SUI-401/tests -v
```
