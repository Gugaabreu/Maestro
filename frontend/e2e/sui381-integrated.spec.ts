import { expect, test, type Page } from '@playwright/test';

const opportunity = '/api/bff/dashboards/company-admin/process-opportunities';

async function login(page: Page, email: string) {
  const password = process.env.SUI381_TEST_PASSWORD?.trim();
  if (!password) throw new Error('Defina SUI381_TEST_PASSWORD com a senha temporária do bootstrap local.');
  await page.goto('/login');
  await page.getByLabel('E-mail corporativo').fill(email);
  await page.getByLabel('Senha', { exact: true }).fill(password);
  const result = page.waitForResponse(response => new URL(response.url()).pathname === '/api/login'
    && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Entrar' }).click();
  const session = await result;
  expect(session.status()).toBe(200);
  await expect(page).not.toHaveURL(/\/login$/);
  return (await session.json()).accessToken as string;
}

test('C01 reconcilia perfil com e sem histórico e ação fundamentada após mudar o período', async ({ page }) => {
  await login(page, 'c01.colaborador.sui381@example.invalid');
  const month = page.getByLabel('Mês final do perfil');
  const profileAt = (period: string) => page.waitForResponse(response => {
    const url = new URL(response.url());
    return url.pathname.endsWith('/collaborator/ai-profiles') && url.searchParams.get('period') === period;
  });
  await expect(month).toHaveValue('2026-07');
  const absent = profileAt('2025-06-01');
  await month.fill('2025-06');
  const absence = await absent;
  expect(absence.status()).toBe(200);
  expect((await absence.json()).resultado.profile_status).toBe('INSUFFICIENT_HISTORY');
  await expect(page.getByText(/ainda não há três meses/i)).toBeVisible();

  const present = profileAt('2026-07-01');
  const actions = page.waitForResponse(response => {
    const url = new URL(response.url());
    return url.pathname.endsWith('/collaborator/ai-recommendations') && url.searchParams.get('period') === '2026-07-01';
  });
  await month.fill('2026-07');
  const profile = await present;
  expect(profile.status()).toBe(200);
  expect((await profile.json()).resultado.profile_id).toBe('P01');
  await expect(page.getByText(/Modelo sui376-kmeans-1\.0\.0/)).toBeVisible();
  const recommendations = await actions;
  expect(recommendations.status()).toBe(200);
  expect((await recommendations.json()).acoes).toEqual(expect.arrayContaining([
    expect.objectContaining({ regra_id: 'REVISAR_USO_PROPRIO', origem: 'ML',
      evidencias: expect.arrayContaining([expect.objectContaining({ fonte: 'SUI-377' })]) }),
  ]));
  await expect(page.getByText('Revisar seus hábitos de uso de IA')).toBeVisible();
});

for (const scenario of [
  { company: 'C01', label: 'Etapas repetidas na maioria dos casos', state: 'REPETICAO_PREDOMINANTE', total: 20, repeated: 17, exceptional: 0 },
  { company: 'C05', label: 'Alguns casos repetiram etapas e houve encaminhamentos a um especialista', state: 'REPETICAO_PARCIAL_COM_EXCECOES', total: 20, repeated: 8, exceptional: 4 },
  { company: 'C09', label: 'Poucos casos para avaliar', state: 'AMOSTRA_INSUFICIENTE', total: 3, repeated: null, exceptional: null },
]) {
  test(scenario.company + ' reconcilia o diagnóstico com a SUI-378 e bloqueia outro tenant', async ({ page, request }) => {
    const token = await login(page, scenario.company.toLowerCase() + '.admin.sui381@example.invalid');
    await page.goto('/admin/oportunidades-processos');
    await expect(page.getByRole('heading', { name: 'Oportunidades de uso de IA' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Diagnóstico de processos', exact: true })).toHaveCount(0);
    const result = page.waitForResponse(response => new URL(response.url()).pathname === opportunity);
    await page.getByRole('button', { name: 'Ver diagnóstico de processos (demonstração)' }).click();
    const response = await result;
    expect(response.status()).toBe(200);
    const diagnostic = await response.json();
    expect(diagnostic.empresaId).toBe(scenario.company);
    expect(diagnostic.estado).toBe(scenario.state);
    expect(diagnostic.evidencias).toMatchObject({ casos: scenario.total, casosComRepeticao: scenario.repeated,
      casosComRotaExcepcional: scenario.exceptional });
    await expect(page.getByText(scenario.label, { exact: true })).toBeVisible();

    if (scenario.repeated === null) {
      expect(diagnostic.proposta).toBeNull();
      await expect(page.getByRole('button', { name: 'Marcar para avaliação' })).toHaveCount(0);
    } else {
      expect(diagnostic.proposta.metrica).toBeTruthy();
      await expect(page.getByRole('heading', { name: /O que testar$/, level: 3 })).toBeVisible();
      await page.getByRole('button', { name: 'Marcar para avaliação' }).click();
      await expect(page.getByText('Marcada para avaliação nesta sessão.')).toBeVisible();
      await page.getByRole('button', { name: 'Rejeitar proposta' }).click();
      await expect(page.getByText('Proposta rejeitada nesta sessão.')).toBeVisible();
    }
    const other = scenario.company === 'C01' ? 'C05' : 'C01';
    const forbidden = await request.get('/api/v1/empresas/' + other + '/processos/PROC-001/diagnostico', {
      headers: { Authorization: 'Bearer ' + token },
    });
    expect(forbidden.status()).toBe(403);
  });
}
