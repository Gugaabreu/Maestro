import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { getAiUsageProfile } from '../../services/aiProfiles';
import { getAdminDashboard } from '../../services/dashboards';
import { dashboardFixture } from '../../test/fixtures/dashboard';
import { AiUsageProfilePanel } from './AiUsageProfilePanel';

vi.mock('../../services/aiProfiles', () => ({ getAiUsageProfile: vi.fn() }));
vi.mock('../../services/dashboards', () => ({ getAdminDashboard: vi.fn(), getPlatformAdminDashboard: vi.fn() }));

beforeEach(() => { vi.mocked(getAiUsageProfile).mockReset(); });

it('preserva ausência e apresenta o perfil quando a nova janela tem inferência', async () => {
  vi.mocked(getAiUsageProfile).mockResolvedValueOnce({
    company_id: 'C01', employee_id: 'E1', period: '2025-06-01', resultado: null,
  }).mockResolvedValueOnce({
    company_id: 'C01', employee_id: 'E1', period: '2025-09-01',
    resultado: {
      model_version: 'sui376-kmeans-1.0.0', profile_status: 'ELIGIBLE',
      usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'P01', profile_name: 'Padrão observado',
      tokens_per_request_3m: 100, distinct_tools_3m: 2, success_rate_3m: 0,
    },
  });
  render(<AiUsageProfilePanel mode="collaborator" companyId="C01" />);
  expect(await screen.findByText('Perfil de uso indisponível para esta janela.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Mês final do perfil'), { target: { value: '2025-09' } });
  expect(await screen.findByText('Padrão observado')).toBeInTheDocument();
  expect(screen.getByText(/0% de sucesso técnico/)).toBeInTheDocument();
  expect(screen.getByText(/Modelo sui376-kmeans-1\.0\.0/)).toBeInTheDocument();
  expect(screen.getByText(/O perfil descreve padrões de uso observados/)).toBeInTheDocument();
});

it('mostra o perfil predominante e sua orientação mesmo com a distribuição departamental suprimida', async () => {
  vi.mocked(getAiUsageProfile).mockResolvedValue({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01', model_version: 'sui376-kmeans-1.0.0',
    distribution: [{
      sample_decision: 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION', profile_id: null,
      profile_name: null, eligible_count: null, profile_count: null, profile_share: null,
    }],
    majority: {
      status: 'DISPONIVEL', profile_id: 'P02', profile_name: 'menos tokens por requisição; maior diversidade de ferramentas',
      profile_share: 0.9375, profile_count: 15, eligible_count: 16, rule_id: 'REVISAR_USO_EQUIPE',
      action: 'Revisar os hábitos de uso de IA com a equipe', rationale: 'Converse com a equipe sobre quando cada ferramenta ajuda.',
    },
  });
  render(<AiUsageProfilePanel mode="manager" companyId="C01" />);
  const panel = screen.getByRole('region', { name: 'Perfis de uso de IA' });
  expect(await screen.findByText('Uso diversificado, com menos tokens por chamada')).toBeInTheDocument();
  expect(panel).toHaveTextContent('93,75%');
  expect(panel).toHaveTextContent('15 de 16 pessoas');
  expect(panel).toHaveTextContent('Revisar os hábitos de uso de IA com a equipe');
  expect(panel).not.toHaveTextContent('Amostra insuficiente');
  expect(panel).not.toHaveTextContent('Sugestões personalizadas indisponíveis');
  expect(panel).not.toHaveTextContent('1 pessoa');
});

it('mostra apenas o perfil predominante do departamento no painel escuro', async () => {
  vi.mocked(getAiUsageProfile).mockResolvedValue({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01', model_version: 'sui376-kmeans-1.0.0',
    distribution: [{
      sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION', profile_id: 'P01', profile_name: 'Uso intensivo e focado',
      eligible_count: 20, profile_count: 12, profile_share: 0.6,
    }],
    majority: {
      status: 'DISPONIVEL', profile_id: 'P01', profile_name: 'mais tokens por requisição; menor diversidade de ferramentas',
      profile_share: 0.6, profile_count: 12, eligible_count: 20, rule_id: 'REVISAR_USO_EQUIPE',
      action: 'Revisar os hábitos de uso de IA com a equipe', rationale: 'Converse com a equipe antes de propor mudanças.',
    },
  });
  render(<AiUsageProfilePanel mode="manager" companyId="C01" />);
  const panel = screen.getByRole('region', { name: 'Perfis de uso de IA' });
  expect(await screen.findByText('Uso intensivo e focado')).toBeInTheDocument();
  expect(panel).toHaveTextContent('60%');
  expect(panel).not.toHaveTextContent('12 pessoas');
  expect(panel).toHaveClass('bg-[#082f30]');
});

it.each([{ distribution: null }, { distribution: [{
  sample_decision: 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION' as const,
  profile_id: null, profile_name: null, eligible_count: null, profile_count: null, profile_share: null,
}] }])('mantém os indicadores empresariais quando o agregado de ML está indisponível ou suprimido (%j)', async ({ distribution }) => {
  vi.mocked(getAiUsageProfile).mockResolvedValue({
    company_id: 'C01', period: '2026-07-01',
    model_version: distribution === null ? null : 'sui376-kmeans-1.0.0', distribution,
  });
  vi.mocked(getAdminDashboard).mockResolvedValueOnce(dashboardFixture());
  render(<AiUsageProfilePanel mode="company-admin" companyId="C01" />);
  expect(await screen.findByText('75%')).toBeInTheDocument();
  expect(screen.getByText('Chamadas fora das regras de uso')).toBeInTheDocument();
  expect(getAdminDashboard).toHaveBeenCalledWith({ period: 'QUARTERLY', referenceMonth: '2026-07' }, expect.any(AbortSignal));
});
