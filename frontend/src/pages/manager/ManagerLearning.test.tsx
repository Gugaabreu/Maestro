import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import * as aprendizado from '../../services/aprendizado';
import { useAuthStore } from '../../store/authStore';
import { useManagerFilters } from '../../store/managerFilters';
import { ManagerLearning } from './ManagerLearning';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/aprendizado');

const oferta: aprendizado.OfertaAprendizado = { ofertaId: '00000000-0000-4000-8000-000000000101', codigoTecnica: 'ML-G01', titulo: 'Ler estado do indicador', estado: 'OFERECIDA', tentativasRestantes: 3 };

beforeEach(() => {
  vi.resetAllMocks();
  useManagerFilters.getState().setReferenceMonth('2026-07');
  useManagerFilters.getState().setMonths(3);
  useAuthStore.setState({ token: 'token', initialized: true, user: { id: 'GESTOR-1', name: 'Gestor', role: 'MANAGER', accessRole: 'MANAGER', company: { id: 'C01', name: 'Empresa' }, department: { id: 'D01', name: 'Engenharia' } } });
  vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue({ ofertas: [], catalogo: [{ codigoTecnica: oferta.codigoTecnica, titulo: oferta.titulo }] });
  vi.mocked(aprendizado.consultarCatalogoEficacia).mockResolvedValue({ inicio: '2026-05-01', fim: '2026-08-01', escopo: 'DEPARTAMENTO', escopoId: 'D01', amostraMinima: 5, ressalvaCausalidade: 'Comparação descritiva.', licoes: [] });
  vi.mocked(aprendizado.pedirLicao).mockResolvedValue(oferta);
  vi.mocked(aprendizado.consultarLicao).mockResolvedValue({ ...oferta, teoria: 'Teoria', conceito: 'Conceito', pratica: 'Prática', enunciadoDesafio: 'Desafio', passosVistos: [], duracaoAlvoSegundos: 120, origem: 'CURADA' });
});

it('usa a janela selecionada do gestor e pede somente uma lição do catálogo dele', async () => {
  render(<MemoryRouter><ManagerLearning /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Aprender com o Maestro' })).toBeInTheDocument();
  expect(aprendizado.efetivarOfertasContextuais).toHaveBeenCalledWith({ tela: 'PAINEL_GESTOR', from: '2026-05-01', to: '2026-08-01' }, expect.any(AbortSignal));
  await waitFor(() => expect(aprendizado.consultarCatalogoEficacia).toHaveBeenCalledWith(
    '2026-05-01', '2026-08-01', expect.any(AbortSignal),
  ));
  fireEvent.click(screen.getByRole('button', { name: 'Pedir lição: Ler estado do indicador' }));
  expect(await screen.findByRole('heading', { name: 'Teoria' })).toBeInTheDocument();
  expect(aprendizado.pedirLicao).toHaveBeenCalledWith('ML-G01', expect.any(AbortSignal));
});
