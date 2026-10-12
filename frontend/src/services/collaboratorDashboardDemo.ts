import type { CollaboratorDashboardData, DashboardPeriod } from './collaboratorDashboard';

const demoData: Record<DashboardPeriod, CollaboratorDashboardData> = {
  BIMONTHLY: {
    period: 'BIMONTHLY',
    currentPeriod: { label: '01 ago – 30 set 2026', from: '2026-08-01', to: '2026-09-30' },
    previousPeriod: { label: '01 jun – 31 jul 2026', from: '2026-06-01', to: '2026-07-31' },
    metrics: {
      aiCalls: { value: 284, previousValue: 241, status: 'AVAILABLE', coveragePercent: 100 },
      tokensPerCall: { value: 510, previousValue: 547, status: 'AVAILABLE', coveragePercent: 98 },
      successRate: { value: 96.8, previousValue: 94.9, status: 'AVAILABLE', coveragePercent: 100 },
    },
    dataSource: 'DEMO',
  },
  QUARTERLY: {
    period: 'QUARTERLY',
    currentPeriod: { label: '01 jul – 30 set 2026', from: '2026-07-01', to: '2026-09-30' },
    previousPeriod: { label: '01 abr – 30 jun 2026', from: '2026-04-01', to: '2026-06-30' },
    metrics: {
      aiCalls: { value: 412, previousValue: 368, status: 'AVAILABLE', coveragePercent: 100 },
      tokensPerCall: { value: 508, previousValue: 532, status: 'AVAILABLE', coveragePercent: 98 },
      successRate: { value: 96.4, previousValue: 95.1, status: 'AVAILABLE', coveragePercent: 100 },
    },
    dataSource: 'DEMO',
  },
  SEMESTERLY: {
    period: 'SEMESTERLY',
    currentPeriod: { label: '01 abr – 30 set 2026', from: '2026-04-01', to: '2026-09-30' },
    previousPeriod: { label: '01 out 2025 – 31 mar 2026', from: '2025-10-01', to: '2026-03-31' },
    metrics: {
      aiCalls: { value: 846, previousValue: 733, status: 'AVAILABLE', coveragePercent: 100 },
      tokensPerCall: { value: 516, previousValue: 541, status: 'AVAILABLE', coveragePercent: 98 },
      successRate: { value: 96.1, previousValue: 94.7, status: 'AVAILABLE', coveragePercent: 100 },
    },
    dataSource: 'DEMO',
  },
};

export function getCollaboratorDashboardDemo(period: DashboardPeriod) {
  return Promise.resolve(demoData[period]);
}
