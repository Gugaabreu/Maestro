import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../store/authStore';
import { ApiError, apiRequest } from './api';

describe('apiRequest', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    sessionStorage.clear();
    useAuthStore.setState({ token: null, user: null, initialized: true });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('envia os cabeçalhos JSON e o token da sessão', async () => {
    useAuthStore.setState({ token: 'token-teste' });
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await apiRequest('/api/teste');

    const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    const headers = options.headers as Headers;
    expect(headers.get('Accept')).toBe('application/json');
    expect(headers.get('Authorization')).toBe('Bearer token-teste');
    expect(headers.get('X-Trace-Id')).toBeTruthy();
    expect(headers.has('Content-Type')).toBe(false);
  });

  it('não envia o token da sessão em uma chamada pública', async () => {
    useAuthStore.setState({ token: 'token-antigo' });
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await apiRequest('/api/login', { authenticated: false });

    const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    const headers = options.headers as Headers;
    expect(headers.has('Authorization')).toBe(false);
    expect(options).not.toHaveProperty('authenticated');
  });

  it('configura JSON somente quando o corpo contém JSON', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await apiRequest('/api/teste', {
      method: 'POST',
      body: JSON.stringify({ nome: 'teste' }),
    });

    const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect((options.headers as Headers).get('Content-Type')).toBe('application/json');
  });

  it('não força JSON para outros tipos de corpo', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await apiRequest('/api/teste', { method: 'POST', body: new FormData() });

    const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect((options.headers as Headers).has('Content-Type')).toBe(false);
  });

  it('preserva texto e um Content-Type informado pelo chamador', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await apiRequest('/api/teste', {
      method: 'POST',
      body: 'conteúdo textual',
      headers: { 'Content-Type': 'text/plain; charset=utf-8' },
    });

    const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect((options.headers as Headers).get('Content-Type')).toBe('text/plain; charset=utf-8');
  });

  it('usa o detail retornado em um ProblemDetail', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ detail: 'Sessão inválida.' }), {
      status: 401,
      headers: { 'Content-Type': 'application/problem+json' },
    }));

    await expect(apiRequest('/api/protegido')).rejects.toMatchObject({
      message: 'Sua sessão expirou ou as credenciais são inválidas.',
      status: 401,
    });
  });

  it('transforma falhas de conexão em erro controlado', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    await expect(apiRequest('/api/teste')).rejects.toMatchObject({
      message: 'Não foi possível conectar. Verifique sua conexão e tente novamente.',
      status: 0,
    });
  });

  it.each([400, 503])('não expõe detalhes técnicos retornados com status %s', async (status) => {
    fetchMock.mockResolvedValue(Response.json({ message: 'Falha no BFF: SQL interno' }, { status }));
    const error = await apiRequest<never>('/api/teste').catch((caught: unknown) => caught as ApiError);
    expect(error).toBeInstanceOf(ApiError);
    expect(error.message).not.toMatch(/BFF|SQL/i);
    expect(error.details).toEqual({ message: 'Falha no BFF: SQL interno' });
  });

  it.each([204, 205])('retorna null para a resposta sem conteúdo %s', async (status) => {
    fetchMock.mockResolvedValue(new Response(null, { status }));

    await expect(apiRequest('/api/teste')).resolves.toBeNull();
  });

  it('rejeita uma resposta de sucesso que não contém JSON válido', async () => {
    fetchMock.mockResolvedValue(new Response('resposta inválida', { status: 200 }));

    await expect(apiRequest('/api/teste')).rejects.toMatchObject({
      message: 'Não foi possível carregar as informações. Tente novamente.',
      status: 200,
    });
  });

  it('preserva o erro de validação emitido pelo parser de contrato', async () => {
    fetchMock.mockResolvedValue(Response.json({ metrics: {} }));
    const contractError = new ApiError('Contrato incompatível.', 502);

    await expect(apiRequest('/api/dashboard', {
      parseResponse: async () => { throw contractError; },
    })).rejects.toBe(contractError);
  });

  it('preserva o cancelamento para o chamador', async () => {
    const abortError = new DOMException('Cancelada', 'AbortError');
    fetchMock.mockRejectedValue(abortError);

    await expect(apiRequest('/api/teste')).rejects.toBe(abortError);
  });

  it('renova a sessão uma vez após 401 e repete a requisição com o novo token', async () => {
    const payload = btoa(JSON.stringify({
      sub: 'EMP-1', company_id: 'COMP-1', roles: ['COLLABORATOR'],
      exp: Math.floor(Date.now() / 1000) + 300,
    })).replace(/=+$/, '');
    const accessToken = `e30.${payload}.assinatura`;
    useAuthStore.setState({ token: 'token-expirado' });
    sessionStorage.setItem('maestro.refreshToken', 'refresh-antigo');
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Expirado' }), { status: 401 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({
        accessToken,
        refreshToken: 'refresh-novo',
        tokenType: 'Bearer',
        accessTokenExpiresAt: new Date(Date.now() + 300_000).toISOString(),
        refreshTokenExpiresAt: new Date(Date.now() + 3_600_000).toISOString(),
      }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await expect(apiRequest('/api/protegido')).resolves.toEqual({ ok: true });

    expect(fetchMock).toHaveBeenCalledTimes(3);
    const refreshBody = JSON.parse(fetchMock.mock.calls[1][1].body as string);
    expect(refreshBody).toEqual({ refreshToken: 'refresh-antigo' });
    expect((fetchMock.mock.calls[2][1].headers as Headers).get('Authorization')).toBe(`Bearer ${accessToken}`);
    expect((fetchMock.mock.calls[2][1].headers as Headers).get('X-Trace-Id'))
      .toBe((fetchMock.mock.calls[0][1].headers as Headers).get('X-Trace-Id'));
    expect(sessionStorage.getItem('maestro.refreshToken')).toBe('refresh-novo');
  });
});
