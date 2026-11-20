import { expect, test } from '@playwright/test';

const email = process.env.SUI392_TEST_EMAIL;
const senha = process.env.SUI392_TEST_PASSWORD;
const titulo = process.env.SUI392_TEST_LESSON_TITLE;
const exemploSintetico = process.env.SUI392_TEST_CHALLENGE_EXAMPLE;

test('colaborador conclui a lição automática, recebe a avaliação e registra a utilidade', async ({ page }) => {
  test.skip(!email || !senha || !titulo || !exemploSintetico,
    'Configure a conta sintética, a lição publicada e o exemplo do desafio para a homologação da SUI-392.');

  await page.goto('/login');
  await page.getByLabel('E-mail corporativo').fill(email!);
  await page.getByLabel('Senha', { exact: true }).fill(senha!);
  await page.getByRole('button', { name: 'Entrar' }).click();
  await page.getByRole('link', { name: 'Praticar com o Maestro' }).click();
  await page.getByRole('button', { name: 'Abrir lição: ' + titulo, exact: true }).click();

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

  await page.getByLabel('Sua resposta').fill(exemploSintetico!);
  await page.getByRole('button', { name: 'Enviar nova tentativa' }).click();
  await expect(page.getByRole('heading', { name: 'Desafio aprovado' })).toBeVisible();
  await expect(page.getByText(/Critérios atendidos:/)).toBeVisible();

  await page.getByLabel('Qual foi a utilidade desta lição?').selectOption('5');
  await page.getByRole('button', { name: 'Salvar nota' }).click();
  await expect(page.getByText('Nota registrada.')).toBeVisible();
  await page.getByRole('button', { name: 'Voltar às lições' }).click();
  const oferta = page.getByRole('listitem').filter({ has: page.getByText(titulo!, { exact: true }) });
  await expect(oferta.filter({ hasText: 'Concluída' })).toBeVisible();
});
