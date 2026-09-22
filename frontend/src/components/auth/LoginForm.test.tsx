import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import * as authModule from '../../services/auth';
import { useAuthStore } from '../../store/authStore';
import { LoginForm } from './LoginForm';

function renderLogin() {
  render(
    <MemoryRouter initialEntries={['/login']}>
      <Routes>
        <Route path="/login" element={<LoginForm />} />
        <Route path="/admin/dashboard" element={<h1>Dashboard administrativo</h1>} />
        <Route path="/colaborador/dashboard" element={<h1>Dashboard do colaborador</h1>} />
      </Routes>
    </MemoryRouter>,
  );
}

function preencherEEnviarLogin() {
  fireEvent.change(screen.getByLabelText('E-mail corporativo'), {
    target: { value: 'pessoa@empresa.com' },
  });
  fireEvent.change(screen.getByLabelText('Senha'), {
    target: { value: 'senha-segura' },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Entrar' }));
}

describe('LoginForm', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
    useAuthStore.setState({ token: null, user: null, initialized: true });
  });

  function createToken(claims: Record<string, unknown>) {
    const payload = btoa(JSON.stringify(claims))
      .replace(/\+/g, '-')
      .replace(/\//g, '_')
      .replace(/=+$/, '');
    return `e30.${payload}.assinatura`;
  }

  function sessionResponse(accessToken: string) {
    return {
      accessToken,
      refreshToken: 'refresh-token',
      tokenType: 'Bearer',
      accessTokenExpiresAt: new Date(Date.now() + 300_000).toISOString(),
      refreshTokenExpiresAt: new Date(Date.now() + 3_600_000).toISOString(),
    };
  }

  it('direciona o administrador global sem vinculá-lo a uma empresa', async () => {
    const accessToken = createToken({
      sub: 'PLATFORM-001',
      roles: ['PLATFORM_ADMIN'],
      exp: Math.floor(Date.now() / 1000) + 300,
    });
    const request = vi.spyOn(authModule, 'login').mockResolvedValue(sessionResponse(accessToken));

    renderLogin();
    preencherEEnviarLogin();

    expect(await screen.findByRole('heading', { name: 'Dashboard administrativo' })).toBeInTheDocument();
    expect(useAuthStore.getState()).toMatchObject({
      token: accessToken,
      user: { id: 'PLATFORM-001', role: 'ADMIN', company: null },
    });
    expect(request).toHaveBeenCalledWith({
      email: 'pessoa@empresa.com',
      password: 'senha-segura',
    });
  });

  it('direciona COLLABORATOR ao dashboard de colaborador', async () => {
    const accessToken = createToken({
      sub: 'EMP-001',
      company_id: 'COMP-001',
      roles: ['COLLABORATOR'],
      exp: Math.floor(Date.now() / 1000) + 300,
    });
    vi.spyOn(authModule, 'login').mockResolvedValue(sessionResponse(accessToken));

    renderLogin();
    preencherEEnviarLogin();

    expect(await screen.findByRole('heading', { name: 'Dashboard do colaborador' })).toBeInTheDocument();
    expect(useAuthStore.getState().user).toMatchObject({
      id: 'EMP-001',
      role: 'COLLABORATOR',
      company: { id: 'COMP-001' },
    });
  });

  it('mantém compatibilidade temporária com token TENANT_USER já emitido', async () => {
    const accessToken = createToken({
      sub: 'EMP-LEGADO',
      company_id: 'COMP-001',
      roles: ['TENANT_USER'],
      exp: Math.floor(Date.now() / 1000) + 300,
    });
    vi.spyOn(authModule, 'login').mockResolvedValue(sessionResponse(accessToken));

    renderLogin();
    preencherEEnviarLogin();

    expect(await screen.findByRole('heading', { name: 'Dashboard do colaborador' })).toBeInTheDocument();
    expect(useAuthStore.getState().user).toMatchObject({
      id: 'EMP-LEGADO',
      role: 'COLLABORATOR',
      company: { id: 'COMP-001' },
    });
  });

  it('rejeita uma resposta sem token de acesso', async () => {
    vi.spyOn(authModule, 'login').mockResolvedValue({
      ...sessionResponse(''),
      accessToken: '',
    });

    renderLogin();
    preencherEEnviarLogin();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'A resposta de autenticação não contém os tokens esperados.',
    );
    expect(useAuthStore.getState().token).toBeNull();
  });

  it('não cria sessão para um papel ainda não suportado', async () => {
    const accessToken = createToken({
      sub: 'EMP-002',
      company_id: 'COMP-001',
      roles: ['DIRECTOR'],
      exp: Math.floor(Date.now() / 1000) + 300,
    });
    vi.spyOn(authModule, 'login').mockResolvedValue(sessionResponse(accessToken));

    renderLogin();
    preencherEEnviarLogin();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O perfil retornado pelo servidor ainda não é suportado.',
    );
    expect(useAuthStore.getState().token).toBeNull();
  });
});
