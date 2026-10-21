import { describe, expect, it } from 'vitest';
import { dashboardFixture } from '../test/fixtures/dashboard';
import { buildDashboardCsv } from './dashboardCsv';

describe('buildDashboardCsv', () => {
  it('exporta período, métricas, comparação e cobertura em CSV compatível com pt-BR', () => {
    const dashboard = dashboardFixture();
    dashboard.metrics[0] = { ...dashboard.metrics[0], atual: { ...dashboard.metrics[0].atual!, valor: 12.5 } };
    const csv = buildDashboardCsv(dashboard);

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(csv).toContain('"Período atual";');
    expect(csv).toContain('01/08/2026 a 30/09/2026');
    expect(csv).toContain('Chamadas de IA');
    expect(csv).toContain('"Cobertura atual (%)"');
    expect(csv).toContain('Registros válidos anteriores');
    expect(csv).toContain('"CONCLUSIVO"');
    expect(csv).toContain(';12,5;');
  });

  it('escapa conteúdo que poderia executar como fórmula em uma planilha', () => {
    const data = dashboardFixture({ formulaVersion: '=HYPERLINK("https://example.test")' });

    expect(buildDashboardCsv(data)).toContain(`'=HYPERLINK(""https://example.test"")`);
  });
});
