import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import * as aprendizado from '../../services/aprendizado';
import { useAuthStore } from '../../store/authStore';
import { AdminLearning } from './AdminLearning';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/aprendizado');

const oferta: aprendizado.OfertaAprendizado = { ofertaId: '00000000-0000-4000-8000-000000000102', codigoTecnica: 'ML-G03', titulo: 'Ler supressão de dados', estado: 'OFERECIDA', tentativasRestantes: 3 };

beforeEach(() => {
  vi.resetAllMocks();
  useAuthStore.setState({ token: 'token', initialized: true, user: { id: 'ADMIN-1', name: 'Admin', role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'C01', name: 'Empresa' } } });
  vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue({ ofertas: [], catalogo: [{ codigoTecnica: oferta.codigoTecnica, titulo: oferta.titulo }] });
  vi.mocked(aprendizado.pedirLicao).mockResolvedValue(oferta);
  vi.mocked(aprendizado.consultarLicao).mockResolvedValue({ ...oferta, teoria: 'Teoria', conceito: 'Conceito', pratica: 'Prática', enunciadoDesafio: 'Desafio', passosVistos: [], duracaoAlvoSegundos: 120, origem: 'CURADA' });
});

it('pede uma lição do catálogo do administrador na tela autorizada', async () => {
  render(<MemoryRouter><AdminLearning /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Aprender com o Maestro' })).toBeInTheDocument();
  expect(aprendizado.efetivarOfertasContextuais).toHaveBeenCalledWith({ tela: 'PAINEL_ADMIN' }, expect.any(AbortSignal));
  fireEvent.click(screen.getByRole('button', { name: 'Pedir lição: Ler supressão de dados' }));
  expect(await screen.findByRole('heading', { name: 'Teoria' })).toBeInTheDocument();
  expect(aprendizado.pedirLicao).toHaveBeenCalledWith('ML-G03', expect.any(AbortSignal));
});
