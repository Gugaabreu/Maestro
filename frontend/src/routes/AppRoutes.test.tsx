import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../store/authStore';
import type { AuthenticatedUser } from '../types/auth';
import { AppRoutes } from './AppRoutes';

vi.mock('../pages/Login', () => ({ Login: () => <h1>Login</h1> }));
vi.mock('../pages/Profile', () => ({ Profile: () => <h1>Meu perfil</h1> }));
vi.mock('../pages/admin/AdminDashboard', () => ({ AdminDashboard: () => <h1>Dashboard administrativo</h1> }));
vi.mock('../pages/admin/AdminLearning', () => ({ AdminLearning: () => <h1>Aprender com o Maestro</h1> }));
vi.mock('../pages/admin/PeopleAccessPage', () => ({ PeopleAccessPage: () => <h1>Pessoas e acessos</h1> }));
vi.mock('../pages/admin/DepartmentsPage', () => ({ DepartmentsPage: () => <h1>Departamentos</h1> }));
vi.mock('../pages/admin/ImportsPage', () => ({ ImportsPage: () => <h1>Importações</h1> }));
vi.mock('../pages/admin/CompaniesPage', () => ({ CompaniesPage: () => <h1>Empresas da plataforma</h1> }));
vi.mock('../pages/manager/ManagerDashboard', () => ({ ManagerDashboard: () => <h1>Dashboard do gestor</h1> }));
vi.mock('../pages/manager/ManagerLearning', () => ({ ManagerLearning: () => <h1>Aprender com o Maestro</h1> }));
vi.mock('../pages/collaborator/CollaboratorDashboard', () => ({ CollaboratorDashboard: () => <h1>Dashboard do colaborador</h1> }));
vi.mock('../pages/collaborator/CollaboratorLearning', () => ({ CollaboratorLearning: () => <h1>Praticar com o Maestro</h1> }));

function user(role: AuthenticatedUser['role'], accessRole?: AuthenticatedUser['accessRole']): AuthenticatedUser {
  return {
    id: 'EMP-001', name: 'Pessoa Teste', role, accessRole,
    company: { id: 'COMP-001', name: 'Empresa Teste' },
  };
}

function renderRoutes(initialPath: string) {
  render(<MemoryRouter initialEntries={[initialPath]}><AppRoutes /></MemoryRouter>);
}

describe('AppRoutes', () => {
  beforeEach(() => {
    useAuthStore.setState({ token: null, user: null, initialized: true });
  });

  it('direciona uma URL inválida e acesso sem sessão para o login', async () => {
    renderRoutes('/rota-inexistente');
    expect(await screen.findByRole('heading', { name: 'Login' })).toBeInTheDocument();
  });

  it('não permite abrir uma rota protegida sem uma sessão válida', async () => {
    renderRoutes('/meu-perfil');
    expect(await screen.findByRole('heading', { name: 'Login' })).toBeInTheDocument();
  });

  it('encaminha a entrada genérica do dashboard para a tela do papel autenticado', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('MANAGER') });
    renderRoutes('/dashboard');
    expect(await screen.findByRole('heading', { name: 'Dashboard do gestor' })).toBeInTheDocument();
  });

  it('impede acesso cruzado entre papéis e preserva a navegação no dashboard permitido', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('COLLABORATOR') });
    renderRoutes('/admin/pessoas');
    expect(await screen.findByRole('heading', { name: 'Dashboard do colaborador' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Pessoas e acessos' })).not.toBeInTheDocument();
  });

  it('permite a jornada de prática ao colaborador autenticado', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('COLLABORATOR') });
    renderRoutes('/colaborador/aprendizado');
    expect(await screen.findByRole('heading', { name: 'Praticar com o Maestro' })).toBeInTheDocument();
  });

  it('redireciona o gestor que abre a rota de prática do colaborador', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('MANAGER') });
    renderRoutes('/colaborador/aprendizado');
    expect(await screen.findByRole('heading', { name: 'Dashboard do gestor' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Praticar com o Maestro' })).not.toBeInTheDocument();
  });

  it('permite ao gestor abrir seu catálogo de aprendizado', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('MANAGER') });
    renderRoutes('/gestor/aprendizado');
    expect(await screen.findByRole('heading', { name: 'Aprender com o Maestro' })).toBeInTheDocument();
  });

  it('permite o catálogo ao admin da empresa e bloqueia o admin da plataforma', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('ADMIN', 'TENANT_ADMIN') });
    const { unmount } = render(<MemoryRouter initialEntries={['/admin/aprendizado']}><AppRoutes /></MemoryRouter>);
    expect(await screen.findByRole('heading', { name: 'Aprender com o Maestro' })).toBeInTheDocument();
    unmount();

    useAuthStore.setState({ token: 'token-valido', user: user('ADMIN', 'PLATFORM_ADMIN') });
    renderRoutes('/admin/aprendizado');
    expect(await screen.findByRole('heading', { name: 'Dashboard administrativo' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Aprender com o Maestro' })).not.toBeInTheDocument();
  });

  it('permite a gestão de empresas somente ao administrador global', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('ADMIN', 'PLATFORM_ADMIN') });
    renderRoutes('/admin/empresas');
    expect(await screen.findByRole('heading', { name: 'Empresas da plataforma' })).toBeInTheDocument();
  });

  it('impede que o administrador de empresa acesse a gestão global de empresas', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('ADMIN', 'TENANT_ADMIN') });
    renderRoutes('/admin/empresas');
    expect(await screen.findByRole('heading', { name: 'Dashboard administrativo' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Empresas da plataforma' })).not.toBeInTheDocument();
  });

  it('permite ao administrador consultar a tela de importações', async () => {
    useAuthStore.setState({ token: 'token-valido', user: user('ADMIN') });
    renderRoutes('/admin/importacoes');
    expect(await screen.findByRole('heading', { name: 'Importações' })).toBeInTheDocument();
  });
});
