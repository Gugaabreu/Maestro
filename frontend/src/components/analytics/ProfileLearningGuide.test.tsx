import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { getProfileGuidance } from '../../services/profileGuidance';
import { ProfileLearningGuide } from './ProfileLearningGuide';

vi.mock('../../services/profileGuidance', () => ({ getProfileGuidance: vi.fn() }));

it('mostra a mudança entre janelas e oferece link direto à lição curada', async () => {
  vi.mocked(getProfileGuidance).mockResolvedValue({
    period: '2026-07-01', profile_status: 'PUBLICADO', profile_id: 'BR', profile_name: 'pedidos mais curtos; uso distribuído em mais dias', model_version: 'sui376-eixos-2.0.0',
    previous_profile_id: 'BL', comparison_status: 'PERFIL_ALTERADO',
    suggestions: [{ lesson_code: 'ML-P04', title: 'Dizer o objetivo e o contexto antes de pedir',
      rationale: 'Prática opcional baseada no perfil.', source: 'REGRA_CATALOGO', base: 'MODELO_ML', rule: 'SUI-402-PERFIL-1.0', evidence: 'profile_id' }],
  });

  render(<MemoryRouter><ProfileLearningGuide companyId="C01" month="2026-07" /></MemoryRouter>);

  expect(await screen.findByText(/Na janela anterior: Flauta \(BL\)\. Agora: Violino \(BR\)\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Abrir lição/ })).toHaveAttribute('href', '/colaborador/aprendizado?licao=ML-P04');
});

it('sem perfil deixa explícito que a orientação é geral', async () => {
  vi.mocked(getProfileGuidance).mockResolvedValue({
    period: '2026-07-01', profile_status: 'INSUFFICIENT_HISTORY', profile_id: null, profile_name: null, model_version: null,
    previous_profile_id: null, comparison_status: 'SEM_COMPARACAO',
    suggestions: [{ lesson_code: 'ML-P04', title: 'Dizer o objetivo e o contexto antes de pedir',
      rationale: 'Lição geral.', source: 'ORIENTACAO_GERAL', base: 'SEM_PERFIL', rule: 'SUI-402-GERAL-1.0', evidence: null }],
  });

  render(<MemoryRouter><ProfileLearningGuide companyId="C01" month="2026-07" /></MemoryRouter>);

  expect(await screen.findByText(/Ainda não há perfil publicado nesta janela/)).toBeInTheDocument();
  expect(screen.getByText('Orientação geral do catálogo')).toBeInTheDocument();
});
