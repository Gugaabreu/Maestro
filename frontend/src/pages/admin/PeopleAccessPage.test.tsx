import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { PropsWithChildren } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as peopleService from '../../services/people';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';
import { PeopleAccessPage } from './PeopleAccessPage';

vi.mock('../../components/layout/AppShell', () => ({
  AppShell: ({ children }: PropsWithChildren) => <>{children}</>,
}));

vi.mock('../../services/people', () => ({
  getPeopleCatalogs: vi.fn(),
  listPeople: vi.fn(),
  createPerson: vi.fn(),
  resetPersonPassword: vi.fn(),
  updatePerson: vi.fn(),
  promotePersonToManager: vi.fn(),
  demoteManagerToCollaborator: vi.fn(),
  updatePersonStatus: vi.fn(),
}));

describe('PeopleAccessPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    usePlatformCompanyStore.getState().clearCompany();
    useAuthStore.setState({
      token: 'token-valido',
      user: {
        id: 'ADMIN-001', name: 'Admin Teste', role: 'ADMIN',
        company: { id: 'COMP-001', name: 'Empresa Teste' },
      },
      initialized: true,
    });
    vi.mocked(peopleService.getPeopleCatalogs).mockResolvedValue({
      empresas: [{ id: 'COMP-001', nome: 'Empresa Teste', empresaId: 'COMP-001' }],
      departamentos: [{ id: 'DEP-001', nome: 'Produto', empresaId: 'COMP-001' }],
      cargos: [{ id: 'ROLE-001', nome: 'Analista', empresaId: 'COMP-001' }],
    });
    vi.mocked(peopleService.listPeople).mockResolvedValue({
      itens: [{
        id: 'EMP-001', empresaId: 'COMP-001', empresaNome: 'Empresa Teste',
        nomeCompleto: 'Ana Souza', email: 'ana@empresa.com', perfil: 'COLLABORATOR',
        departamentoId: 'DEP-001', departamentoNome: 'Produto', cargoId: 'ROLE-001',
        cargoNome: 'Analista', ativo: true, senioridade: 'PLENO',
        dataContratacao: '2025-03-10', centroCusto: 'CC-01',
      }],
      total: 1, totalPaginas: 1, pagina: 0, tamanho: 20,
    });
  });

  it('abre o detalhe da pessoa selecionada sem perder o contexto da lista', async () => {
    render(<MemoryRouter><PeopleAccessPage /></MemoryRouter>);

    fireEvent.click((await screen.findByText('Ana Souza')).closest('button')!);

    const detail = await screen.findByRole('dialog', { name: 'Detalhes da pessoa' });
    expect(detail).toHaveTextContent('ana@empresa.com');
    expect(detail).toHaveTextContent('Produto');
    expect(detail).toHaveTextContent('Analista');
    expect(screen.getByText('Mostrando 1–1 de 1')).toBeInTheDocument();
  });

  it('moderador consulta somente a empresa mantida no contexto global', async () => {
    useAuthStore.setState({
      token: 'token-moderador', initialized: true,
      user: { id: 'PLATFORM-1', name: 'Moderador', role: 'ADMIN', accessRole: 'PLATFORM_ADMIN', company: null },
    });
    usePlatformCompanyStore.getState().selectCompany({ id: 'COMP-002', name: 'Empresa Dois' });
    vi.mocked(peopleService.getPeopleCatalogs).mockResolvedValue({
      empresas: [{ id: 'COMP-002', nome: 'Empresa Dois', empresaId: 'COMP-002' }],
      departamentos: [], cargos: [],
    });
    vi.mocked(peopleService.listPeople).mockResolvedValue({
      itens: [], total: 0, totalPaginas: 0, pagina: 0, tamanho: 20,
    });

    render(<MemoryRouter><PeopleAccessPage /></MemoryRouter>);

    await waitFor(() => expect(peopleService.getPeopleCatalogs).toHaveBeenCalledWith(expect.any(AbortSignal), 'COMP-002'));
    await waitFor(() => expect(peopleService.listPeople).toHaveBeenCalledWith(
      expect.objectContaining({ empresas: ['COMP-002'] }), expect.any(AbortSignal),
    ));
  });
});
