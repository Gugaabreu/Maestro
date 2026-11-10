# Fixture de desenvolvimento do dashboard do gestor

Esta carga cria dados demonstrativos para os indicadores de segurança e utilidade de respostas no departamento `C01-D01`, em janeiro de 2026:

- 449 avaliações de chamadas bem-sucedidas, com média 4,0/5;
- 1 evento de segurança associado ao departamento `C01-D01`.

## Aplicação

Use somente em banco local/de desenvolvimento, depois de aplicar as migrations e carregar os 17 CSVs sintéticos originais:

```powershell
./scripts/environment/Apply-ManagerDashboardDemo.ps1
```

O script usa as credenciais de `backend/.env` e aplica a carga por uma transação. Para usar um PostgreSQL acessível diretamente pelo host, informe o caminho do `psql`:

```powershell
./scripts/environment/Apply-ManagerDashboardDemo.ps1 -PsqlPath 'C:\Program Files\PostgreSQL\17\bin\psql.exe'
```

## Segurança e repetição

- A carga não altera os CSVs originais e não sobrescreve avaliações existentes.
- Uma faixa de `rated_at` reservada identifica apenas as avaliações criadas por esta fixture. Ao reaplicá-la, essas avaliações são recriadas de forma determinística.
- O evento usa um `event_id` reservado; conflito com conteúdo diferente interrompe e reverte a transação.
- O script interrompe a carga se a base não tiver os pré-requisitos esperados. Ele não deve ser aplicado em produção.

Para ver os indicadores demonstrativos, selecione janeiro de 2026 e o período **Mês escolhido**. Períodos que incluam dezembro continuam sujeitos aos eventos históricos sem departamento e não devem ser apresentados como cobertura completa.
