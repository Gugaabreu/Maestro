import { expect, test, type Page } from '@playwright/test';

const nomesDaFixture = [
  'E2E_BASE_URL',
  'SUI392_TEST_EMAIL',
  'SUI392_TEST_PASSWORD',
  'SUI392_TEST_LESSON_TITLE',
  'SUI392_TEST_CHALLENGE_EXAMPLE',
] as const;

type NomeDaFixture = (typeof nomesDaFixture)[number];
let fixture: Record<NomeDaFixture, string>;

test.use({ channel: process.env.SUI392_BROWSER_CHANNEL });

test.beforeAll(() => {
  const ausentes = nomesDaFixture.filter((nome) => !process.env[nome]?.trim());
  if (ausentes.length) {
    throw new Error('Configure a homologação SUI-392. Variáveis ausentes: ' + ausentes.join(', '));
  }
  fixture = Object.fromEntries(
    nomesDaFixture.map((nome) => [nome, process.env[nome] as string]),
  ) as Record<NomeDaFixture, string>;
});

async function entrarComo(page: Page, email: string) {
  await page.goto('/login');
  await page.getByLabel('E-mail corporativo').fill(email);
  await page.getByLabel('Senha', { exact: true }).fill(fixture.SUI392_TEST_PASSWORD);
  await page.getByRole('button', { name: 'Entrar' }).click();
}

test('colaborador conclui a lição automática pelo mascote e confere o progresso salvo', async ({ page }) => {
  test.setTimeout(120_000);
  await page.setViewportSize({ width: 390, height: 844 });
  await entrarComo(page, fixture.SUI392_TEST_EMAIL);
  const mascote = page.getByRole('button', { name: 'Aprender com o Maestro', exact: true });
  await mascote.focus();
  await page.keyboard.press('Enter');

  const aprender = page.getByRole('region', { name: 'Aprendizado com o Maestro' });
  const entender = aprender.getByRole('button', { name: 'Entender', exact: true });
  await expect(entender).toBeEnabled();

  const areaAprendizado = await aprender.boundingBox();
  const areaFiltros = await page.getByRole('region', { name: 'Filtros', exact: true }).boundingBox();
  if (!areaAprendizado || !areaFiltros) throw new Error('As áreas do mascote e dos filtros devem estar visíveis.');
  expect(areaAprendizado.y + areaAprendizado.height).toBeLessThanOrEqual(areaFiltros.y);

  await entender.click();
  const jornada = page.getByRole('dialog', { name: fixture.SUI392_TEST_LESSON_TITLE, exact: true });
  await expect(jornada.getByRole('heading', { name: 'Teoria' })).toBeVisible();

  const areaJornada = await jornada.boundingBox();
  if (!areaJornada) throw new Error('O modal da lição deve estar visível.');
  expect(areaJornada.x).toBeGreaterThanOrEqual(0);
  expect(areaJornada.x + areaJornada.width).toBeLessThanOrEqual(390);

  if (process.env.SUI403_EXPECTED_LESSON_ORIGIN === 'GERADA') {
    await expect(jornada.getByText(/Variante gerada previamente/)).toBeVisible();
  }

  await page.setViewportSize({ width: 1280, height: 900 });
  for (const etapa of ['Conceito', 'Prática', 'Desafio']) {
    await jornada.getByRole('button', { name: 'Próxima etapa' }).click();
    await expect(jornada.getByRole('heading', { name: etapa })).toBeVisible();
  }

  await jornada.getByLabel('Sua resposta').fill('Preparar uma lista vazia.');
  await jornada.getByRole('button', { name: 'Enviar desafio' }).click();
  await expect(jornada.getByRole('heading', { name: 'Desafio ainda não aprovado' })).toBeVisible();
  await expect(jornada.getByText(/Critérios a melhorar:/)).toBeVisible();
  await expect(jornada.getByText('Tentativas restantes: 2')).toBeVisible();

  await jornada.getByLabel('Sua resposta').fill(fixture.SUI392_TEST_CHALLENGE_EXAMPLE);
  await jornada.getByRole('button', { name: 'Enviar nova tentativa' }).click();
  await expect(jornada.getByRole('heading', { name: 'Desafio aprovado' })).toBeVisible();
  await expect(jornada.getByText(/Critérios atendidos:/)).toBeVisible();

  await jornada.getByLabel('Qual foi a utilidade desta lição?').selectOption('5');
  await jornada.getByRole('button', { name: 'Salvar nota' }).click();
  await expect(jornada.getByText('Nota registrada.')).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(jornada).toBeHidden();
  await expect(mascote).toBeFocused();

  await page.goto('/colaborador/aprendizado');
  const oferta = page.getByRole('listitem').filter({ has: page.getByText(fixture.SUI392_TEST_LESSON_TITLE, { exact: true }) });
  await expect(oferta.filter({ hasText: 'Concluída' })).toBeVisible();
});

const emailDispensa = process.env.SUI403_DISMISS_TEST_EMAIL?.trim();

if (emailDispensa) {
  test('dispensa gravada pelo mascote permanece após recarregar o painel', async ({ page }) => {
    await entrarComo(page, emailDispensa);
    const mascote = page.getByRole('button', { name: 'Aprender com o Maestro', exact: true });
    await mascote.click();
    const sugestao = page.getByRole('listitem')
      .filter({ has: page.getByText(fixture.SUI392_TEST_LESSON_TITLE, { exact: true }) });

    const resposta = page.waitForResponse(response => response.request().method() === 'POST'
      && new URL(response.url()).pathname.startsWith('/api/bff/aprendizado/ofertas/')
      && new URL(response.url()).pathname.endsWith('/dispensa'));
    await sugestao.getByRole('button', { name: 'Agora não' }).click();

    expect((await resposta).status()).toBe(204);
    await expect(mascote).toBeFocused();
    await page.reload();
    await mascote.click();
    await expect(page.getByText('Nenhuma sugestão para este painel agora.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Entender' })).toHaveCount(0);
  });
}
