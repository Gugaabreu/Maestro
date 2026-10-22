import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as ranking from '../../services/ranking';
import { ApiError } from '../../services/api';
import { RankingWeightsSettings } from './RankingWeightsSettings';

vi.mock('../../services/ranking');

describe('RankingWeightsSettings', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(ranking.getRankingWeights).mockResolvedValue({ met03: 3, met04: 3, met09: 3, configurado: false });
    vi.mocked(ranking.saveRankingWeights).mockImplementation(async (weights) => ({ ...weights, configurado: true }));
  });

  it('carrega e salva os pesos Likert definidos pelo Admin da Empresa', async () => {
    render(<RankingWeightsSettings />);
    const met03 = await screen.findByLabelText('Peso MET-03 · Tokens por chamada');
    fireEvent.change(met03, { target: { value: '1' } });
    fireEvent.change(screen.getByLabelText('Peso MET-04 · Taxa de sucesso'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Salvar pesos' }));

    await waitFor(() => expect(ranking.saveRankingWeights).toHaveBeenCalledWith({ met03: 1, met04: 5, met09: 3 }));
    expect(await screen.findByRole('status')).toHaveTextContent('Pesos salvos');
  });

  it('distingue falta de permissão na consulta e impede salvar valores padrão', async () => {
    vi.mocked(ranking.getRankingWeights).mockRejectedValue(new ApiError('Você não tem permissão para realizar esta ação.', 403));
    render(<RankingWeightsSettings />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Sua conta não tem permissão');
    expect(screen.getByRole('button', { name: 'Salvar pesos' })).toBeDisabled();
    expect(screen.getByLabelText('Peso MET-03 · Tokens por chamada')).toBeDisabled();
    expect(ranking.saveRankingWeights).not.toHaveBeenCalled();
  });

  it('explica quando a sessão não é reconhecida ao consultar os pesos', async () => {
    vi.mocked(ranking.getRankingWeights).mockRejectedValue(new ApiError('Sua sessão expirou ou as credenciais são inválidas.', 401));
    render(<RankingWeightsSettings />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Sua sessão expirou ou não foi reconhecida');
  });
});
