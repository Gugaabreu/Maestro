import { describe, expect, it, vi } from 'vitest';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { getAdminDashboard } from '../../services/dashboards';
import { loadSeries } from './AdminAnalyticsDashboard';

vi.mock('../../services/dashboards', () => ({ getAdminDashboard: vi.fn() }));

describe('série mensal do dashboard administrativo', () => {
  it('reúne os meses atuais e anteriores em ordem cronológica sem duplicar chamadas', async () => {
    vi.mocked(getAdminDashboard).mockImplementation(async (filters) => {
      const month = filters?.referenceMonth;
      if (month === '2026-06') return dashboardFixture({
        currentPeriod: { from: '2026-06-01T00:00:00', to: '2026-07-01T00:00:00', label: 'junho' },
        previousPeriod: { from: '2026-05-01T00:00:00', to: '2026-06-01T00:00:00', label: 'maio' },
      });
      return dashboardFixture({
        currentPeriod: { from: '2026-04-01T00:00:00', to: '2026-05-01T00:00:00', label: 'abril' },
        previousPeriod: { from: '2026-03-01T00:00:00', to: '2026-04-01T00:00:00', label: 'março' },
      });
    });
    const signal = new AbortController().signal;
    const points = await loadSeries('2026-06', 3, 'DEP-1', 'TOOL-1', signal);
    expect(points.map((point) => point.month)).toEqual(['2026-04', '2026-05', '2026-06']);
    expect(points[2].calls?.valor).toBe(120);
    expect(points[1].calls?.valor).toBe(119);
    expect(getAdminDashboard).toHaveBeenCalledTimes(2);
    expect(getAdminDashboard).toHaveBeenCalledWith({ period: 'MONTHLY', referenceMonth: '2026-06', departmentId: 'DEP-1', toolId: 'TOOL-1' }, signal);
  });
});
