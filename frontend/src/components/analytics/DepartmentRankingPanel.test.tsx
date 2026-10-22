import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as ranking from '../../services/ranking';
import { DepartmentRankingPanel } from './DepartmentRankingPanel';
import { listDepartments } from '../../services/departments';

vi.mock('../../services/ranking');
vi.mock('../../services/departments');

describe('DepartmentRankingPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(ranking.getManagerRanking).mockResolvedValue({
      formulaVersion: 'ranking-v2-zscore-1',
      periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
      pesos: { met03: 2, met04: 5, met09: 3, configurado: true },
      metricas: [], quantidadePosicoes: 2,
      colaboradores: [
        { funcionarioId: 'F-1', nome: 'Ana', posicao: 1, dentroDoTop: true, pontuacaoFinal: 1.25, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-2', nome: 'Bia', posicao: 2, dentroDoTop: true, pontuacaoFinal: 0.75, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-3', nome: 'Caio', posicao: 2, dentroDoTop: true, pontuacaoFinal: 0.75, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-4', nome: 'Duda', posicao: 4, dentroDoTop: false, pontuacaoFinal: -0.25, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-5', nome: 'Sem dados', posicao: null, dentroDoTop: false, pontuacaoFinal: null, estadoDados: 'INELEGIVEL_DADOS_INSUFICIENTES', metricasInconclusivas: ['MET-09'] },
      ],
    });
  });

  it('mostra somente o Top calculado pela API e informa o peso e a cobertura incompleta', async () => {
    render(<DepartmentRankingPanel mode="manager" period="BIMONTHLY" />);

    expect(await screen.findByText('Ana')).toBeInTheDocument();
    expect(screen.getByText('Bia')).toBeInTheDocument();
    expect(screen.getByText('Caio')).toBeInTheDocument();
    expect(screen.queryByText('Duda')).not.toBeInTheDocument();
    expect(screen.getByText(/Pesos: MET-03 2 · MET-04 5 · MET-09 3/)).toBeInTheDocument();
    expect(screen.getByText(/1 colaborador\(es\) não aparecem no ranking/)).toBeInTheDocument();
    expect(screen.queryByLabelText('Departamento')).not.toBeInTheDocument();
    expect(ranking.getManagerRanking).toHaveBeenCalledWith('BIMONTHLY', expect.any(AbortSignal));
  });

  it('mantém visível a falha ao carregar departamentos sem confundi-la com seleção vazia', async () => {
    vi.mocked(listDepartments).mockRejectedValue(new Error('Falha ao consultar departamentos'));
    render(<DepartmentRankingPanel mode="company-admin" period="BIMONTHLY" />);

    expect(await screen.findByText(/Não foi possível carregar os departamentos: Falha ao consultar departamentos/)).toBeInTheDocument();
    expect(screen.queryByText('Selecione um departamento para ver o ranking.')).not.toBeInTheDocument();
  });
});
