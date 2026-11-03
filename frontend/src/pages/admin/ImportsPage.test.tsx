import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as imports from '../../services/importacoes';
import { useAuthStore } from '../../store/authStore';
import { ImportsPage } from './ImportsPage';

vi.mock('../../services/importacoes');
vi.mock('../../services/profile', () => ({ getMyProfile: vi.fn(() => Promise.reject()), profileDisplayName: vi.fn() }));

const attempt = {
  id: 'ATT-1', empresaId: 'COMP-1', usuarioId: 'USER-1', loteId: 'BATCH-1',
  nomeArquivo: 'ai_usage_logs.csv', nomeArquivoVerificado: true, tipoArquivo: 'AI_USAGE_LOGS',
  versaoEsquema: 'v1', versaoProcessamento: 1, status: 'CONFIRMADO' as const,
  codigoFalha: null, iniciadaEm: '2026-09-20T10:00:00Z', finalizadaEm: '2026-09-20T10:01:00Z',
  total: 2, aceitos: 2, rejeitados: 0, corrigidos: 0, pendentes: 0, cancelados: 0,
  contagemCorrigidosCompleta: true,
};

describe('ImportsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({ token: 'token', initialized: true, user: { id: 'USER-1', name: 'Admin', role: 'ADMIN', company: { id: 'COMP-1', name: 'Empresa' } } });
    vi.mocked(imports.listImportAttempts).mockResolvedValue({ itens: [attempt], pagina: 0, tamanho: 20, totalElementos: 1, totalPaginas: 1 });
    vi.mocked(imports.getImportReport).mockResolvedValue({ empresaId: 'COMP-1', inicio: '', fim: '', tentativas: 1, total: 2, aceitos: 2, rejeitados: 0, corrigidos: 0, pendentes: 0, cancelados: 0, tentativasContagemCorrigidosIncompleta: 0 });
    vi.mocked(imports.getImportBatch).mockResolvedValue({ id: 'BATCH-1', empresaId: 'COMP-1', nomeArquivo: 'ai_usage_logs.csv', tipoArquivo: 'AI_USAGE_LOGS', versaoEsquema: 'v1', versaoProcessamento: 1, loteAnteriorId: null, loteDuplicadoDeId: null, status: 'CONFIRMADO', totalLinhas: 2, linhasValidas: 2, linhasInvalidas: 0, criadoEm: '', confirmadoEm: '', canceladoEm: null });
    vi.mocked(imports.getImportPreview).mockResolvedValue({ loteId: 'BATCH-1', status: 'CONFIRMADO', linhas: [{ numero: 2, valida: true, erro: null, dados: { usage_id: 'U1' } }], pagina: 0, tamanho: 20, totalElementos: 1, totalPaginas: 1 });
  });

  it('exibe histórico e relatório reais do tenant sem oferecer upload', async () => {
    render(<MemoryRouter><ImportsPage /></MemoryRouter>);
    expect(await screen.findByText('ai_usage_logs.csv')).toBeInTheDocument();
    expect(screen.getByText(/Relatório reconciliado/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /upload|enviar arquivo/i })).not.toBeInTheDocument();
    expect(imports.listImportAttempts).toHaveBeenCalledWith('COMP-1', 0, 20, expect.any(AbortSignal));
  });

  it('consulta detalhe e preview do lote no tenant autenticado', async () => {
    render(<MemoryRouter><ImportsPage /></MemoryRouter>);
    fireEvent.click(await screen.findByRole('button', { name: 'Ver lote de ai_usage_logs.csv' }));
    expect(await screen.findByRole('dialog', { name: 'Detalhes do lote' })).toBeInTheDocument();
    await waitFor(() => expect(imports.getImportBatch).toHaveBeenCalledWith('COMP-1', 'BATCH-1'));
    expect(screen.getByText('Linha 2')).toBeInTheDocument();
  });

  it('não informa reconciliação quando o relatório não pôde ser carregado', async () => {
    vi.mocked(imports.getImportReport).mockRejectedValue(new Error('Relatório indisponível'));
    render(<MemoryRouter><ImportsPage /></MemoryRouter>);
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível consultar as importações.');
    expect(screen.queryByText(/Relatório reconciliado/)).not.toBeInTheDocument();
  });
});
