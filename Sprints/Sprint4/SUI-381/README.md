# SUI-381 Homologação integrada do Maestro

O recorte de release congela funcionalidades em 13/11/2026. O aceite da sprint está previsto para 16/11 e a apresentação para 24/11. O ambiente oficial é o Compose local com banco sintético isolado. Ícaro representa o PO na sessão de aceite. A data da sessão e o resultado aguardam registro.

## Reproduzir o ambiente

Execute da raiz do projeto, no PowerShell. Gere o JAR com `mvn clean verify` em `backend` e os estáticos com `npm ci` e `npm run build` em `frontend`. O override monta esses resultados nas imagens de runtime do projeto. Se o build do frontend estiver em outro diretório, aponte `SUI381_FRONTEND_DIST` para ele. Crie um arquivo de ambiente fora do repositório usando `backend/.env.example` como referência. Defina `DB_NAME` com prefixo `maestro_sui381_`, use uma senha local temporária de bootstrap, um segredo JWT exclusivo e portas livres para PostgreSQL, backend, BFF e frontend. Use um nome de projeto Compose exclusivo para o volume da validação.

```powershell
$envFile = 'C:/caminho/privado/sui381.env'
$compose = @('--project-name','maestro-sui381','--env-file',$envFile,
  '-f','compose.yaml','-f','Sprints/Sprint4/SUI-381/compose.homologacao.yaml')
docker compose @compose up -d --build --wait postgres backend bff frontend
docker compose @compose up -d --no-deps initial-data
```

Aguarde o relatório com `status: SUCCESS` da carga C01 em `/tmp/initial-load-all.json` no contêiner `initial-data`. O SQL abaixo habilita as contas de C01 e cria os cadastros mínimos de C05 e C09 para os cenários de processo. Os eventos da SUI-378 já vêm do recurso versionado no JAR. As contas usam a senha temporária do bootstrap local. O script confere o nome do banco e o marcador sintético de C01.

```powershell
docker compose @compose cp Sprints/Sprint4/SUI-381/contas-homologacao.sql postgres:/tmp/sui381-contas.sql
docker compose @compose exec -T postgres sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/sui381-contas.sql'
```

Gere e publique os perfis usando o [procedimento SUI-377](../SUI-377/README.md) e o artefato autorizado. Gere o SQL fora do Git, copie para o PostgreSQL do mesmo Compose e aplique com `psql -X -v ON_ERROR_STOP=1`. Publique as recomendações de julho de 2026 depois dos perfis, seguindo o [procedimento SUI-315](../SUI-315/README.md). No Compose, o comando pode ser executado com `docker compose @compose exec -T backend java -jar /app/app.jar` e os argumentos do guia SUI-315. Aguarde a confirmação de publicação do lote antes de encerrar a rotina. A SUI-379 lê o recurso privado incorporado ao backend e fica disponível para os tenants sintéticos marcados.

Para repetir a homologação com uma base limpa, crie um novo projeto Compose e um novo nome de banco. Use `docker compose @compose down` para encerrar os serviços do projeto da homologação quando terminar.

No diretório `frontend`, defina `E2E_BASE_URL` com a URL local do frontend e `SUI381_TEST_PASSWORD` com a senha temporária do bootstrap. Execute `npm run test:e2e -- sui381-integrated.spec.ts`. O navegador Chromium do Playwright deve estar disponível na máquina.

## Evidências e aceite

- [Roteiro](roteiro.md) para homologação e apresentação.
- [Registro de aceite](aceite.md) para SHA, pipeline, dados, evidências, defeitos e feedback de Ícaro.
- [Recorte de requisitos](recorte-requisitos.md) para conciliar o mestre v5 e a matriz sem perder a visão histórica.

O pipeline de release deve registrar o SHA, o resultado de `mvn clean verify`, JaCoCo, complexidade e os testes do BFF e frontend. Execute o Playwright no ambiente oficial e registre o cenário, o esperado e o observado. Separe o resultado técnico do aceite e da adequação julgada por pessoas.
