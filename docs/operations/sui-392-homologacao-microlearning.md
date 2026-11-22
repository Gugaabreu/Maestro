# SUI-392 — Homologação da jornada de microlearning

A homologação usa frontend, BFF, backend e PostgreSQL reais. A fixture cria uma lição automática e uma conta de colaborador sintética. O cenário compara a conclusão no navegador com o que foi gravado no banco. Quando o catálogo publicado já tem uma `ML-P01` ativa, a fixture a desativa nesse banco descartável para carregar a própria lição, com o identificador e a rubrica esperados pelo teste. O cenário de publicação do conteúdo curado é validado separadamente.

## Ambiente isolado

Use PowerShell 7, Docker Compose, o cliente `psql`, Node e as dependências de `frontend` instaladas. Para rodar com Chromium, execute `npx playwright install chromium` em `frontend`. Em Windows com Edge instalado, defina `SUI392_BROWSER_CHANNEL=msedge` no processo.

Suba uma instância local separada, com um nome de projeto Compose novo e as portas livres. O banco deve começar vazio e se chamar `sui392_app` ou `sui392_app_final`. O backend aplica as migrations e provisiona `sui392.bootstrap@example.invalid`. Use um shell dedicado para manter as credenciais de teste no processo.

```powershell
$env:DB_NAME = 'sui392_app'
$env:DB_USERNAME = 'sui392'
$env:DB_PASSWORD = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
$env:POSTGRES_PORT = '55432'
$env:BACKEND_PORT = '18080'
$env:BFF_PORT = '13001'
$env:FRONTEND_PORT = '15173'
$env:AUTH_JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$env:AUTH_BOOTSTRAP_ADMIN_EMAIL = 'sui392.bootstrap@example.invalid'
$env:AUTH_BOOTSTRAP_ADMIN_PASSWORD = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
$env:VITE_API_URL = ''
$env:OPENAI_API_KEY = ''
$nomeProjeto = 'sui392-homologacao-' + (Get-Date -Format yyyyMMddHHmmss)
docker compose --env-file backend/.env.example -p $nomeProjeto up -d --build postgres backend bff frontend
```

Na raiz do repositório, após o Compose indicar que os serviços estão saudáveis, execute a homologação. O script aplica a fixture, fornece as variáveis ao Playwright e confere as gravações.

```powershell
$env:PGPASSWORD = $env:DB_PASSWORD
pwsh ./scripts/environment/Test-Sui392Homologacao.ps1 -BaseUrl http://127.0.0.1:15173 -DatabasePort 55432 -DatabaseUser sui392 -PsqlPath 'C:/Program Files/PostgreSQL/16/bin/psql.exe'
```

Informe o caminho do `psql` instalado no seu ambiente. A fixture valida o nome do banco e a existência do bootstrap sintético. Use uma instância nova a cada execução completa para preservar o estado inicial do desafio. Encerre o projeto isolado com `docker compose --env-file backend/.env.example -p $nomeProjeto down`.

## Comando dedicado e evidência

Em um ambiente isolado que já tem a fixture aplicada e o desafio por responder, também é possível executar `npm run test:e2e:aprendizado` a partir de `frontend`. O teste exige `E2E_BASE_URL`, `SUI392_TEST_EMAIL`, `SUI392_TEST_PASSWORD`, `SUI392_TEST_LESSON_TITLE` e `SUI392_TEST_CHALLENGE_EXAMPLE`. A falta de configuração encerra a execução com falha e lista os nomes ausentes.

O script grava `artifacts/playwright/sui-392-homologacao.json` com o commit base, a indicação de alterações locais, o resultado e a conferência de quatro etapas, uma reprovação, uma aprovação e nota 5. Traces, vídeos e capturas de tela ficam desativados. Use o JSON de homologação como evidência na revisão.

## Execução registrada

Em 20/11/2026 às 15:45 UTC, a candidata local sobre `4db4d61ec79caaa0492be8f59ec37090aff0d47f` passou no Edge em Windows, com build do frontend servido por Vite, BFF e backend locais, e PostgreSQL 16.14 isolado com Flyway V1–V40. O roteiro executou o cenário em `sui392_app_final`: um teste aprovado, sem saltos. Às 15:58 UTC, a validação foi repetida em um banco novo após a correção de concorrência, com o mesmo resultado e duração total de 19 s. O PostgreSQL confirmou uma oferta concluída, quatro etapas, reprovação seguida de aprovação e nota de utilidade 5 em ambas as execuções. A execução registrada usou os serviços locais. O roteiro acima também permite subir a pilha isolada via Compose.

Na mesma candidata, `mvn -B -ntp -Ppostgres-integration -Dit.test=PostgreSqlSchemaIT clean verify` aprovou 1.019 testes da suíte regular e 17 de integração em PostgreSQL, sem falhas ou saltos. O JaCoCo registrou 93,59% de linhas, 90,77% de branches e complexidade máxima de 10 por método ou construtor, sendo 9 no módulo de aprendizado. O BFF aprovou 57 testes, e o frontend aprovou 167 testes e o build. O gate comparativo do Jenkins usa a `main` como referência e deve ser verificado no commit publicado.
