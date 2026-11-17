import { expect, test, type Page } from '@playwright/test';
import type { DashboardMetric } from '../src/services/dashboards';
import type { RecurrenceDetail, RecurrenceList } from '../src/services/recurrenceOpportunities';

const company = 'C01';
const dataMonth = '2026-07';
const emptyMonth = '2025-05';
const dashboardPath = '/api/bff/dashboards/company-admin';
const recurrencesPath = `${dashboardPath}/recurrence-opportunities`;
const formatNumber = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });

type DashboardResponse = {
  period: 'MONTHLY';
  currentPeriod: RecurrenceList['periodo'];
  metrics: DashboardMetric[];
};

async function loginAsAdmin(page: Page) {
  const password = process.env.SUI381_TEST_PASSWORD?.trim();
  if (!password) throw new Error('Defina SUI381_TEST_PASSWORD com a senha temporária do bootstrap local.');

  await page.goto('/login');
  await page.getByLabel('E-mail corporativo').fill('c01.admin.sui381@example.invalid');
  await page.getByLabel('Senha', { exact: true }).fill(password);
  const login = page.waitForResponse(response =>
    new URL(response.url()).pathname === '/api/login' && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Entrar' }).click();

  const response = await login;
  expect(response.status()).toBe(200);
  await expect(page).not.toHaveURL(/\/login$/);
  const { accessToken }: { accessToken: string } = await response.json();
  return accessToken;
}

function responseFor(page: Page, path: string, query: Record<string, string>) {
  return page.waitForResponse(response => {
    const url = new URL(response.url());
    return response.request().method() === 'GET' && url.pathname === path
      && Object.entries(query).every(([name, value]) => url.searchParams.get(name) === value);
  });
}

function currentMetric(dashboard: DashboardResponse, id: string) {
  const metric = dashboard.metrics.find(item => item.metricId === id)?.atual;
  if (!metric || metric.status !== 'CONCLUSIVO' || metric.valor === null) {
    throw new Error(`A massa de ${dataMonth} deveria retornar ${id} conclusiva para ${company}.`);
  }
  return metric.valor;
}

test('admin C01 vê ações diferentes para uso, custo e segurança com dados reais', async ({ page }) => {
  await loginAsAdmin(page);

  const result = responseFor(page, dashboardPath, { period: 'MONTHLY', referenceMonth: dataMonth });
  await page.goto('/admin/metricas');
  await page.getByLabel('Até o mês das análises').fill(dataMonth);
  await page.getByLabel('Período das análises').selectOption('1');

  const response = await result;
  expect(response.status()).toBe(200);
  const dashboard: DashboardResponse = await response.json();
  expect(dashboard.period).toBe('MONTHLY');
  expect(dashboard.currentPeriod.inicioInclusivo).toMatch(/^2026-07-01T/);
  expect(dashboard.currentPeriod.fimExclusivo).toMatch(/^2026-08-01T/);

  const calls = currentMetric(dashboard, 'MET-01');
  expect(calls).toBeGreaterThan(0);
  await page.getByRole('button', { name: /Chamadas de IA/ }).click();
  await expect(page.getByRole('region', { name: 'Indicador Chamadas de IA' }))
    .toContainText(formatNumber.format(calls));
  const usageAction = page.getByRole('region', { name: 'O que fazer agora' });
  await expect(usageAction).toContainText(/Compare quantas chamadas cada área fez|Veja quais áreas fizeram mais chamadas/);
  await expect(usageAction).not.toContainText(/skill corporativa/i);

  const cost = currentMetric(dashboard, 'MET-05');
  expect(cost).toBeGreaterThan(0);
  await page.getByRole('tab', { name: 'Custos e orçamento' }).click();
  await page.getByRole('button', { name: /Custo total/ }).click();
  await expect(page.getByRole('region', { name: 'Indicador Custo total' }))
    .toContainText(`US$ ${formatNumber.format(cost)}`);
  const costAction = page.getByRole('region', { name: 'O que fazer agora' });
  await expect(costAction).toContainText(/Compare o valor com a fatura|Compare o número de chamadas e o valor médio/);
  await expect(costAction).not.toContainText(/skill corporativa/i);

  const alerts = currentMetric(dashboard, 'MET-10');
  expect(alerts).toBe(0);
  await page.getByRole('tab', { name: 'Política e segurança' }).click();
  await page.getByRole('button', { name: /Alertas de segurança/ }).click();
  const securityIndicator = page.getByRole('region', { name: 'Indicador Alertas de segurança' });
  await expect(securityIndicator.getByText(formatNumber.format(alerts), { exact: true }).first()).toBeVisible();
  await expect(page.getByRole('region', { name: 'Manter o monitoramento de segurança' }))
    .toContainText('A taxa de eventos foi zero neste período.');
});

test('admin C01 verifica oportunidade, abstenção e isolamento entre empresas', async ({ page, request }) => {
  const token = await loginAsAdmin(page);
  const period = `${dataMonth}-01`;
  const listResult = responseFor(page, recurrencesPath, { period });
  await page.goto('/admin/oportunidades-processos');
  const month = page.getByLabel('Até o mês das análises');
  await month.fill(dataMonth);
  await expect(month).toHaveValue(dataMonth);

  const listResponse = await listResult;
  expect(listResponse.status()).toBe(200);
  const list: RecurrenceList = await listResponse.json();
  expect(list).toMatchObject({
    empresaId: company,
    estado: 'OPORTUNIDADE_DISPONIVEL',
    periodo: { inicioInclusivo: '2026-07-01T00:00:00Z', fimExclusivo: '2026-08-01T00:00:00Z' },
    fonte: 'AI_USAGE_LOGS',
    versaoRegra: 'recorrencia-contexto-v1',
    minimoChamadas: 10,
  });
  const { chamadasContextualizadas, chamadasElegiveis } = list.cobertura;
  await expect(page.getByRole('region', { name: 'Síntese das oportunidades' })).toContainText(
    `${formatNumber.format(chamadasContextualizadas)} de ${formatNumber.format(chamadasElegiveis)} pedidos com projeto e aplicativo identificados`,
  );
  expect(list.oportunidades.length).toBeGreaterThan(0);
  const item = list.oportunidades[0];
  expect(item.chamadas).toBeGreaterThanOrEqual(list.minimoChamadas);

  const detailResult = responseFor(page, `${recurrencesPath}/${item.contextoId}`, { period });
  const opportunity = page.getByRole('button', { name: /Contexto 01/ });
  await expect(opportunity).toContainText(item.titulo);
  await expect(opportunity).toContainText(`${formatNumber.format(item.chamadas)} pedidos à IA`);
  await opportunity.click();

  const detailResponse = await detailResult;
  expect(detailResponse.status()).toBe(200);
  const detail: RecurrenceDetail = await detailResponse.json();
  expect(detail).toMatchObject({
    empresaId: company,
    periodo: list.periodo,
    fonte: list.fonte,
    versaoRegra: list.versaoRegra,
    oportunidade: item,
  });
  const { proposta, evidencias, justificativa } = detail.oportunidade;
  expect(evidencias.registrosConsolidados).toBeGreaterThan(0);
  expect(proposta.acao).toMatch(/confira com a equipe.*se for o caso.*se forem tarefas diferentes/i);
  await expect(page.getByRole('heading', { name: 'Próximo passo' })).toBeVisible();
  await expect(page.getByText(proposta.acao, { exact: true })).toBeVisible();
  await expect(page.getByText(justificativa, { exact: true })).toBeVisible();
  await expect(page.getByText(`Fonte: registros de uso de IA · Regra: ${list.versaoRegra}`, { exact: true })).toBeVisible();

  const otherCompany = '/api/v1/empresas/C05/oportunidades-recorrencia';
  const auth = { headers: { Authorization: `Bearer ${token}` }, params: { period } };
  const forbidden = await request.get(otherCompany, auth);
  expect(forbidden.status()).toBe(403);
  const forbiddenDetail = await request.get(`${otherCompany}/${item.contextoId}`, auth);
  expect(forbiddenDetail.status()).toBe(403);

  const emptyResult = responseFor(page, recurrencesPath, { period: `${emptyMonth}-01` });
  await month.fill(emptyMonth);
  const emptyResponse = await emptyResult;
  expect(emptyResponse.status()).toBe(200);
  const empty: RecurrenceList = await emptyResponse.json();
  expect(empty).toMatchObject({
    empresaId: company,
    estado: 'DADOS_INSUFICIENTES',
    cobertura: { chamadasElegiveis: 0, chamadasContextualizadas: 0 },
    oportunidades: [],
  });
  await expect(page.getByRole('heading', { name: 'Nesse mês não encontramos nada' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Próximo passo' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: /Contexto 01/ })).toHaveCount(0);
});
