# SUI-405 — Insights de decisão para gestor e administrador

## Escopo

- `ML-I01` é disponibilizada no painel do gestor quando o ranking autorizado do seu departamento tem ao menos um colaborador elegível.
- O sinal é categórico: não há limiar de pontuação, posição, produtividade ou confiança.
- `ML-G01` continua dependente de uma métrica inconclusiva apresentada no painel do gestor. Na C01 de demonstração, a MET-11 do departamento do gestor é intencionalmente inconclusiva: a carga de avaliações de utilidade cobre somente `C01-D05`, e não a área do gestor.
- `ML-I02` continua dependente de alerta FinOps ativo de orçamento. As severidades e os limiares de 70% (aviso) e 90% (crítico) pertencem ao FinOps, não à SUI-405.

## Limites e proteção de dados

O sinal de `ML-I01` consulta o caso de uso de ranking sob o contexto autenticado. O ranking aplica o departamento permitido ao gestor. A oferta apenas informa a existência da oportunidade: não devolve nomes, posições, pontuações, nem métricas individuais.

O administrador de plataforma não pode executar o comando contextual de gestor. Colaborador e administrador da empresa também não podem declarar a tela de gestor.

## Carga de demonstração C01

Use [`seed-sui405-demo.sql`](../../scripts/environment/seed-sui405-demo.sql) somente depois de importar a base sintética C01. A carga exige `C01`, o colaborador demonstrativo ativo `C01-E0205` e o gestor demonstrativo `C01-E0007` responsável pelo próprio departamento. A ocorrência de risco usa o departamento real do colaborador; ela é independente da cena do gestor. A carga cria ou atualiza dois alertas sintéticos para a competência `2026-07`:

- risco bloqueado para a cena da `ML-P01`;
- orçamento em 72% para a cena da `ML-I02`.

O ranking do gestor não recebe dados fabricados: a base C01 local verificada em 23/11/2026 já possuía 3.427 usos de 96 colaboradores no departamento autorizado em julho/2026.

O alerta FinOps pode ser resolvido pelo agendamento diário. Para a apresentação de 24/11/2026, a execução de 00:10 UTC ocorre às 21:10 de 23/11 no horário de São Paulo: reaplique a carga depois desse horário ou confira o estado `ATIVO` antes de abrir a conta administrativa. O Compose local deixa esse agendamento desabilitado por padrão, salvo `FINOPS_ALERTS_SCHEDULING_ENABLED=true` no arquivo local. O procedimento completo [`Apply-NexoCodeDemo.ps1`](../../scripts/environment/Apply-NexoCodeDemo.ps1) também carrega as variantes revisadas da SUI-391 e estas cenas da SUI-405; a fixture isolada da SUI-392 não é aplicada sobre a C01.

## Evidências técnicas

- SHA de partida: `b513f437`.
- Migração: `V48__learning_insight_ranking_gestor.sql`.
- Teste focado: `mvn --batch-mode test -Dtest=SinaisAprendizadoTests,JornadaAprendizadoTests,LearningTriggersPaineisMigrationTests,AprendizadoHttpTests`.
- Resultado: 43 testes aprovados em 23/11/2026.
- `mvn --batch-mode clean verify`: 1.105 testes aprovados; JaCoCo com 93,59% de linhas e 90,90% de branches; complexidade máxima por método igual a 10.

## Pendência de ambiente PostgreSQL

Em 23/11/2026, `mvn --batch-mode verify -Ppostgres-integration` não iniciou as suítes de integração: o perfil tentou autenticar no PostgreSQL local como `qsoft_app` e a senha configurada não corresponde ao container em execução. O Failsafe registrou 199 erros de inicialização de contexto, antes de executar os casos de teste. A V48 foi validada em banco H2 por `LearningTriggersPaineisMigrationTests`; a reexecução do perfil PostgreSQL requer alinhar as variáveis locais de banco, sem alterar a migration.

## Homologação e aceite humano

A carga C01 foi aplicada no Compose local e as cenas de colaborador, gestor e
administrador foram revisadas por Rodrigo Neiland em 23/11/2026, usando julho/2026.
O aceite funcional não elimina a pendência técnica de alinhar a autenticação do perfil
PostgreSQL descrita acima; ela permanece registrada para a próxima execução da suíte.

| Data | Revisor | Perfil/cena | Decisão |
| --- | --- | --- | --- |
| 23/11/2026 | Rodrigo Neiland | Colaborador ML-P01, gestor ML-G01/ML-I01 e admin ML-I02 | Aprovado para apresentação com ressalva de ambiente |
