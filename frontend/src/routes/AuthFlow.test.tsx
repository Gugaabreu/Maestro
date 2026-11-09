import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from './AppRoutes';
import { SessionBootstrap } from './SessionBootstrap';
import { useAuthStore } from '../store/authStore';
import { dashboardApiResponse } from '../test/fixtures/dashboard';

function accessToken() {
  const payload = btoa(JSON.stringify({
    sub: 'EMP-001', name: 'Pessoa Teste', company_id: 'COMP-001',
    roles: ['COLLABORATOR'], exp: Math.floor(Date.now() / 1000) + 300,
  })).replace(/=+$/, '');
  return `e30.${payload}.assinatura`;
}

describe('fluxo integrado de autenticação', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    sessionStorage.clear();
    useAuthStore.setState({ token: null, user: null, initialized: false });
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => vi.unstubAllGlobals());

  it('faz login, libera a rota protegida e revoga a sessão no logout', async () => {
    fetchMock.mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/api/login')) {
        return new Response(JSON.stringify({
        accessToken: accessToken(), refreshToken: 'refresh-1', tokenType: 'Bearer',
        accessTokenExpiresAt: new Date(Date.now() + 300_000).toISOString(),
        refreshTokenExpiresAt: new Date(Date.now() + 3_600_000).toISOString(),
        }), { status: 200 });
      }
      if (url.endsWith('/api/v1/me')) {
        return new Response(JSON.stringify({
        id: 'EMP-001', nomeCompleto: 'Pessoa Teste', nomePreferencia: null,
        avatarDataUrl: null, email: 'pessoa@empresa.com', empresaId: 'COMP-001',
        empresaNome: 'Empresa Teste', departamentoId: 'DEP-001', departamentoNome: 'Produto',
        cargo: 'Analista', senioridade: 'Pleno', dataContratacao: '2025-03-10',
        centroCusto: null, gerenteNome: null, perfil: 'COLLABORATOR', ativo: true,
        ultimoAcesso: null,
        }), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.includes('/api/bff/dashboards/collaborator')) {
        return new Response(JSON.stringify(dashboardApiResponse()), { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      if (url.endsWith('/api/logout')) return new Response(null, { status: 204 });
      throw new Error(`Requisição inesperada no teste: ${url} ${init?.method ?? 'GET'}`);
    });

    render(
      <MemoryRouter initialEntries={['/login']}>
        <SessionBootstrap><AppRoutes /></SessionBootstrap>
      </MemoryRouter>,
    );

    fireEvent.change(await screen.findByLabelText('E-mail corporativo'), { target: { value: 'pessoa@empresa.com' } });
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'senha-segura' } });
    fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));

    await screen.findByText('Empresa Teste');
    expect(await screen.findByRole('region', { name: 'Indicadores pessoais' })).toBeInTheDocument();
    const profileMenu = screen.getByRole('button', { name: 'Abrir menu de Pessoa Teste' });
    expect(useAuthStore.getState().token).toBeTruthy();
    const dashboardCall = fetchMock.mock.calls.find(([input]) => String(input).includes('/api/bff/dashboards/collaborator'));
    expect(dashboardCall).toBeDefined();
    expect(String(dashboardCall?.[0])).not.toMatch(/employeeId|userId/i);
    expect(new Headers(dashboardCall?.[1]?.headers).get('Authorization')).toBe(`Bearer ${useAuthStore.getState().token}`);
    fireEvent.click(profileMenu);
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Sair' }));

    expect(await screen.findByRole('heading', { name: 'Boas-vindas ao Maestro' })).toBeInTheDocument();
    expect(useAuthStore.getState().token).toBeNull();
    expect(sessionStorage.getItem('maestro.refreshToken')).toBeNull();
    const logoutCall = fetchMock.mock.calls.find(([input]) => String(input).endsWith('/api/logout'));
    expect(logoutCall).toBeDefined();
    expect(JSON.parse(logoutCall?.[1]?.body as string)).toEqual({ refreshToken: 'refresh-1' });
  });
});
