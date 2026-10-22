import { afterEach, describe, expect, it, vi } from 'vitest';
import { dashboardFixture } from '../test/fixtures/dashboard';
import { buildDashboardCsv, downloadDashboardCsv } from './dashboardCsv';

const context = {
  view: 'Dashboard administrativo da empresa',
  scope: 'Empresa do usuário autenticado',
  companyId: 'COMP-1',
  companyName: 'Empresa Um',
  departmentId: 'DEP-1',
  departmentName: 'Produto',
  toolId: 'TOOL-1',
  toolName: 'Ferramenta Um',
};

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('buildDashboardCsv', () => {
  it('exporta período, métricas, comparação e cobertura em CSV compatível com pt-BR', () => {
    const dashboard = dashboardFixture();
    dashboard.metrics[0] = { ...dashboard.metrics[0], atual: { ...dashboard.metrics[0].atual!, valor: 12.5 } };
    dashboard.metrics[3] = {
      ...dashboard.metrics[3],
      atual: { ...dashboard.metrics[3].atual!, valor: null, status: 'INCONCLUSIVO', cobertura: {
        ...dashboard.metrics[3].atual!.cobertura, observacao: 'Fonte sem registros.', percentual: null,
      } },
    };
    const csv = buildDashboardCsv(dashboard, context);

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(csv).toContain('"Período atual";');
    expect(csv).toContain('01/08/2026 a 30/09/2026');
    expect(csv).toContain('Chamadas de IA');
    expect(csv).toContain('"Cobertura atual (%)"');
    expect(csv).toContain('Registros válidos anteriores');
    expect(csv).toContain('"CONCLUSIVO"');
    expect(csv).toContain(';12,5;');
    expect(csv).toContain('"Empresa";"Empresa Um"');
    expect(csv).toContain('"Fonte dos dados";"BFF / API de métricas"');
    expect(csv).toContain('"ID da empresa";"COMP-1"');
    expect(csv).toContain('"Filtro de departamento";"Produto (DEP-1)"');
    expect(csv).toContain('"Filtro de ferramenta";"Ferramenta Um (TOOL-1)"');
    expect(csv).toContain('"Observação atual"');
    expect(csv).toContain('"Fonte sem registros."');
  });

  it('escapa conteúdo que poderia executar como fórmula em uma planilha', () => {
    const data = dashboardFixture({ formulaVersion: '=HYPERLINK("https://example.test")' });

    expect(buildDashboardCsv(data, context)).toContain(`'=HYPERLINK(""https://example.test"")`);
  });

  it('baixa o arquivo com a data final inclusiva e libera a URL temporária', () => {
    vi.useFakeTimers();
    const createObjectUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:dashboard');
    const revokeObjectUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

    downloadDashboardCsv(dashboardFixture(), context);

    expect(createObjectUrl).toHaveBeenCalledWith(expect.any(Blob));
    expect(click).toHaveBeenCalledOnce();
    expect((click.mock.instances[0] as HTMLAnchorElement).download)
      .toBe('maestro-indicadores-bimonthly-20260801-20260930.csv');
    expect(document.querySelector('a[href="blob:dashboard"]')).not.toBeInTheDocument();
    vi.runAllTimers();
    expect(revokeObjectUrl).toHaveBeenCalledWith('blob:dashboard');
  });
});
