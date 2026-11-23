import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { efetivarOfertasContextuais, type ContextoAprendizado } from './aprendizado';

vi.mock('./api', () => ({ apiRequest: vi.fn() }));

describe('ofertas contextuais de aprendizado', () => {
  beforeEach(() => vi.clearAllMocks());

  const contextos: ContextoAprendizado[] = [
    { tela: 'PAINEL_COLABORADOR' },
    { tela: 'PAINEL_ADMIN' },
    { tela: 'PAINEL_GESTOR', from: '2026-08-01', to: '2026-10-01' },
  ];

  it.each(contextos)('envia o contexto de $tela ao BFF', async (contexto) => {
    const { signal } = new AbortController();
    await efetivarOfertasContextuais(contexto, signal);

    expect(apiRequest).toHaveBeenCalledWith('/api/bff/aprendizado/ofertas/contextuais', {
      method: 'POST',
      body: JSON.stringify(contexto),
      signal,
    });
  });
});
