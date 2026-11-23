import { expect, test, type Page } from '@playwright/test';

/**
 * SUI-398 — o administrador altera o limiar de repetições e a tela Recomendações do
 * agente passa a usar o novo valor.
 *
 * O mês é fixado em 2026-07 de propósito: a base sintética da C01 termina em julho de
 * 2026 e o seletor de período começa no último mês completo. Sem fixar, a lista viria
 * vazia nos dois lados da comparação e o teste passaria sem provar nada.
 */

const dataMonth = '2026-07';
const settingsPath = '/api/bff/ranking/company-admin/recurrence-settings';
const recurrencesPath = '/api/bff/dashboards/company-admin/recurrence-opportunities';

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

/** Deixa a configuração no padrão documentado antes e depois do cenário. */
async function restaurarPadrao(page: Page, accessToken: string) {
  const resposta = await page.request.put(settingsPath, {
    headers: { Authorization: `Bearer ${accessToken}` },
    data: { minimoChamadas: 10, custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null },
  });
  expect(resposta.ok()).toBeTruthy();
}

function listaDoMes(page: Page) {
  return page.waitForResponse(response => {
    const url = new URL(response.url());
    return response.request().method() === 'GET'
      && url.pathname === recurrencesPath
      && url.searchParams.get('period') === `${dataMonth}-01`;
  });
}

test('admin altera o limiar e a lista de recomendacoes muda', async ({ page }) => {
  test.setTimeout(120_000);
  const accessToken = await loginAsAdmin(page);
  await restaurarPadrao(page, accessToken);

  try {
    // Fixa o mês com dados antes de medir qualquer coisa.
    await page.goto('/admin/oportunidades-processos');
    const mes = page.getByLabel('Até o mês das análises');
    const primeiraCarga = listaDoMes(page);
    await mes.fill(dataMonth);
    await expect(mes).toHaveValue(dataMonth);
    const comPadrao = await (await primeiraCarga).json();

    expect(comPadrao.minimoChamadas).toBe(10);
    expect(comPadrao.origemLimiar).toBe('PADRAO');
    expect(comPadrao.oportunidades.length).toBeGreaterThan(0);
    await expect(page.getByText(/Limiar: 10 chamadas \(padrão do sistema\)/)).toBeVisible();

    // Um limiar acima do maior contexto do mês tem que esvaziar a lista.
    const limiarAlto = String(Math.max(...comPadrao.oportunidades.map((item: { chamadas: number }) => item.chamadas)) + 1);

    await page.goto('/admin/pesos-ranking');
    await expect(page.getByRole('heading', { name: 'Configurações' })).toBeVisible();
    const agente = page.getByRole('region', { name: 'Quando o agente deve sugerir uma solução?' });
    await expect(agente.getByText('10 pedidos')).toBeVisible();

    const simulacao = agente.getByRole('region', { name: /Efeito deste limiar em/ });
    await agente.getByLabel(/Pedidos para ativar/).fill(limiarAlto);
    await expect(simulacao.getByText(/Nenhum grupo de projeto e aplicativo chega a esse número/)).toBeVisible();

    await agente.getByRole('button', { name: /Salvar configuração/ }).click();
    await expect(agente.getByRole('status')).toContainText(`passa a usar ${Number(limiarAlto).toLocaleString('pt-BR')} pedidos como limiar`);

    // A tela de recomendações refaz a consulta ao ser aberta e reflete o novo limiar.
    const segundaCarga = listaDoMes(page);
    await page.goto('/admin/oportunidades-processos');
    const comConfigurado = await (await segundaCarga).json();

    expect(comConfigurado.minimoChamadas).toBe(Number(limiarAlto));
    expect(comConfigurado.origemLimiar).toBe('CONFIGURADO');
    expect(comConfigurado.oportunidades).toHaveLength(0);
    await expect(page.getByText(/definido pelo administrador/)).toBeVisible();
  } finally {
    await restaurarPadrao(page, accessToken);
  }
});
