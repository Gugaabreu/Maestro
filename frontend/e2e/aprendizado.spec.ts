import { expect, test } from '@playwright/test';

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

test('colaborador conclui a lição automática, recebe a avaliação e registra a utilidade', async ({ page }) => {
  test.setTimeout(120_000);
  await page.goto('/login');
  await page.getByLabel('E-mail corporativo').fill(fixture.SUI392_TEST_EMAIL);
  await page.getByLabel('Senha', { exact: true }).fill(fixture.SUI392_TEST_PASSWORD);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await page.getByRole('link', { name: 'Praticar com o Maestro' }).click();
  await page.getByRole('button', { name: 'Abrir lição: ' + fixture.SUI392_TEST_LESSON_TITLE, exact: true }).click();

  await expect(page.getByRole('heading', { name: 'Teoria' })).toBeVisible();
  for (const etapa of ['Conceito', 'Prática', 'Desafio']) {
    await page.getByRole('button', { name: 'Próxima etapa' }).click();
    await expect(page.getByRole('heading', { name: etapa })).toBeVisible();
  }

  await page.getByLabel('Sua resposta').fill('Preparar uma lista vazia.');
  await page.getByRole('button', { name: 'Enviar desafio' }).click();
  await expect(page.getByRole('heading', { name: 'Desafio ainda não aprovado' })).toBeVisible();
  await expect(page.getByText(/Critérios a melhorar:/)).toBeVisible();
  await expect(page.getByText('Tentativas restantes: 2')).toBeVisible();

  await page.getByLabel('Sua resposta').fill(fixture.SUI392_TEST_CHALLENGE_EXAMPLE);
  await page.getByRole('button', { name: 'Enviar nova tentativa' }).click();
  await expect(page.getByRole('heading', { name: 'Desafio aprovado' })).toBeVisible();
  await expect(page.getByText(/Critérios atendidos:/)).toBeVisible();

  await page.getByLabel('Qual foi a utilidade desta lição?').selectOption('5');
  await page.getByRole('button', { name: 'Salvar nota' }).click();
  await expect(page.getByText('Nota registrada.')).toBeVisible();
  await page.getByRole('button', { name: 'Voltar às lições' }).click();
  const oferta = page.getByRole('listitem').filter({ has: page.getByText(fixture.SUI392_TEST_LESSON_TITLE, { exact: true }) });
  await expect(oferta.filter({ hasText: 'Concluída' })).toBeVisible();
});
