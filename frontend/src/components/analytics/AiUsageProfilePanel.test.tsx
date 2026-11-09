import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { getAiUsageProfile } from '../../services/aiProfiles';
import { AiUsageProfilePanel } from './AiUsageProfilePanel';

vi.mock('../../services/aiProfiles', () => ({ getAiUsageProfile: vi.fn() }));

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
});

it('mostra supressão departamental sem converter contagens em zero', async () => {
  vi.mocked(getAiUsageProfile).mockResolvedValue({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01', model_version: 'sui376-kmeans-1.0.0',
    distribution: [{
      sample_decision: 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION', profile_id: null,
      profile_name: null, eligible_count: null, profile_count: null, profile_share: null,
    }],
  });
  render(<AiUsageProfilePanel mode="manager" companyId="C01" />);
  expect(await screen.findByText(/Amostra insuficiente/)).toBeInTheDocument();
  expect(screen.queryByText(/0 colaboradores/)).not.toBeInTheDocument();
});
