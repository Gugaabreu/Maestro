import { expect, test, type Page } from '@playwright/test';

const metricTitles: Array<string | RegExp> = [
  'Chamadas de IA', 'Adoção de IA', 'Tokens por chamada', /Chamadas bem-sucedidas|Taxa de sucesso/,
  'Custo total', 'Custo por chamada', 'Orçamento consumido', 'Custo sem modelo',
  'Uso fora da política', 'Eventos de segurança',
];

type Profile = 'TENANT_ADMIN' | 'PLATFORM_ADMIN' | 'MANAGER' | 'COLLABORATOR';

function required(name: string) {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Defina ${name} no processo que executa o Playwright.`);
  return value;
}

async function login(page: Page, profile: Profile) {
  await page.goto('/login', { waitUntil: 'commit' });
  await page.getByLabel('E-mail corporativo').fill(required(`MVP_SMOKE_${profile}_EMAIL`));
  await page.getByLabel('Senha', { exact: true }).fill(required(`MVP_SMOKE_${profile}_PASSWORD`));
  await page.getByRole('button', { name: 'Entrar' }).click();
  await expect(page).not.toHaveURL(/\/login$/);
}

async function expectMetricCards(page: Page, metricIds = metricTitles.map((_, index) => `MET-${String(index + 1).padStart(2, '0')}`)) {
  for (const [index, metricId] of metricIds.entries()) {
    const title = metricTitles[Number(metricId.slice(-2)) - 1] ?? metricTitles[index];
    const card = page.locator(`[data-metric-id="${metricId}"]`);
    await expect(card).toHaveCount(1);
    await expect(card).toBeVisible();
    await expect(card.getByRole('heading', { name: title })).toBeVisible();
    await expect(card).not.toHaveAttribute('data-metric-state', 'ABSENT');
    await expect(card).not.toContainText('Não retornado');
  }
}

async function expectDefaultPeriod(page: Page) {
  await expect(page.getByLabel('Período')).toHaveValue('BIMONTHLY');
  await expect(page.getByText(/fórmula /).first()).toBeVisible();
}

test.describe('SUI-360 — métricas por perfil em navegador real', () => {
  test('TENANT_ADMIN visualiza as dez métricas do próprio tenant', async ({ page }) => {
    await login(page, 'TENANT_ADMIN');
    await expect(page).toHaveURL(/\/admin\/dashboard$/);
    await expectDefaultPeriod(page);
    await expectMetricCards(page);
  });

  test('PLATFORM_ADMIN seleciona a empresa antes de visualizar as dez métricas', async ({ page }) => {
    await login(page, 'PLATFORM_ADMIN');
    await page.getByLabel('Empresa').selectOption(required('MVP_SMOKE_DEMO_COMPANY_ID'));
    await expect(page.getByLabel('Empresa')).toHaveValue(required('MVP_SMOKE_DEMO_COMPANY_ID'));
    await expectDefaultPeriod(page);
    await expectMetricCards(page);
  });

  test('MANAGER visualiza as dez métricas do departamento autorizado', async ({ page }) => {
    await login(page, 'MANAGER');
    await expect(page).toHaveURL(/\/gestor\/dashboard$/);
    await expect(page.getByText('Escopo definido pela sessão')).toBeVisible();
    await expect(page.getByRole('combobox', { name: 'Departamento', exact: true })).toHaveCount(0);
    await expectDefaultPeriod(page);
    await expectMetricCards(page);
  });

  test('COLLABORATOR visualiza somente o painel pessoal previsto pela interface', async ({ page }) => {
    await login(page, 'COLLABORATOR');
    await expect(page).toHaveURL(/\/colaborador\/dashboard$/);
    await expect(page.getByRole('heading', { name: 'Seu perfil pessoal' })).toBeVisible();
    await expect(page.getByText('Visão privada do seu perfil')).toBeVisible();
    await expect(page.getByText(/Zero é um resultado válido/)).toBeVisible();
    await expect(page.getByRole('combobox', { name: 'Departamento', exact: true })).toHaveCount(0);
    await expectDefaultPeriod(page);
    await expectMetricCards(page, ['MET-01', 'MET-03', 'MET-04']);
  });

  test('distingue zero conclusivo de métrica ausente na massa controlada', async ({ page }) => {
    await login(page, 'PLATFORM_ADMIN');
    await page.getByLabel('Empresa').selectOption(required('MVP_SMOKE_INCOMPLETE_COMPANY_ID'));
    const zeroCard = page.locator(`[data-metric-id="${required('MVP_SMOKE_ZERO_METRIC_ID')}"]`);
    await expect(zeroCard).toHaveAttribute('data-metric-state', 'CONCLUSIVE');
    await expect(zeroCard).toHaveAttribute('data-metric-value', '0');
    const absentCard = page.locator(`[data-metric-id="${required('MVP_SMOKE_ABSENT_METRIC_ID')}"]`);
    await expect(absentCard).toHaveAttribute('data-metric-state', /^(ABSENT|INCONCLUSIVE)$/);
    await expect(absentCard).not.toHaveAttribute('data-metric-value', '0');
    await expect(absentCard).toContainText(/Não retornado|Sem dados no período|Inconclusivo|Sem registros válidos/);
  });
});
