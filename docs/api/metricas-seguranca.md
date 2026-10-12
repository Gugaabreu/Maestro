# MET-09 e MET-10 — contrato de aplicação `1.0-rc1`

## Escopo

Esta implementação fornece o caso de uso interno `ConsultarMetricasSegurancaUseCase` para consumo pela futura API de métricas da SUI-356. Nenhum endpoint HTTP foi criado nesta task para evitar duplicação de contrato e autorização.

Toda consulta exige `empresaId`, início inclusivo e fim exclusivo. Ferramenta e departamento são filtros opcionais. As consultas SQL aplicam o tenant diretamente sobre logs de uso, eventos, aprovações e departamentos.

## MET-09 — uso fora da política

Fórmula:

```text
chamadas fora da política / chamadas totais × 100
```

As quantidades são ponderadas por `request_count`. Uma chamada é permitida somente quando:

1. existe aprovação para `company_id + ai_tool_id`;
2. `approval_status` é `Aprovado`;
3. `approval_date` não é posterior ao timestamp do uso;
4. o departamento do uso está explicitamente associado à aprovação.

Qualquer condição ausente ou inconclusiva bloqueia por padrão. A evidência é agregada por ferramenta, departamento e regra aplicada:

- `PERMITIDO`;
- `APROVACAO_AUSENTE`;
- `STATUS_NAO_APROVADO`;
- `APROVACAO_POSTERIOR_AO_USO`;
- `DEPARTAMENTO_NAO_PERMITIDO`.

A cobertura informa quantas chamadas possuíam aprovação e alguma configuração de departamentos. Uma negativa segura por ausência de política continua no numerador, mas reduz a cobertura.

Na estrutura atualmente disponível, a permissão equivalente a “todos os departamentos” é representada pela associação explícita de todos os departamentos do tenant. Não existe um valor curinga persistível na tabela normalizada.

## MET-10 — eventos de segurança por 10 mil chamadas

Fórmula:

```text
COUNT(DISTINCT event_id) / chamadas totais × 10.000
```

O numerador e o denominador usam o mesmo tenant, período e filtros. Os eventos são preservados individualmente por `event_id`; política, tipo e severidade servem apenas como dimensões agregadas. Eventos correlatos não são apresentados como um incidente porque a base não possui `incident_id` confiável.

Quando há filtro departamental em MET-10, o departamento é obtido do cadastro atual do funcionário, pois `security_events` não possui um snapshot de departamento. Esse limite de cobertura fica explícito até que a origem passe a registrar o departamento no momento do evento.

Quando não existem chamadas no denominador, MET-09 e MET-10 retornam `INDISPONIVEL` e valor nulo. Zero somente é apresentado quando há denominador válido e numerador igual a zero.

## Testes

```powershell
cd backend
mvn "-Dtest=MetricasSegurancaPersistenceTests" test
```

Os testes cobrem uso permitido, departamento bloqueado, política ausente com deny-by-default, eventos relacionados preservados individualmente, denominador zero e isolamento entre tenants.

O perfil `postgres-integration` também executa `MetricasSegurancaPostgreSqlIT`, validando os cálculos e o SQL nativo contra a base PostgreSQL descartável do CI.
