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
      metricas: [
        { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
        { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
        { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
      ], quantidadePosicoes: 2,
      colaboradores: [
        { funcionarioId: 'F-1', nome: 'Ana', posicao: 1, dentroDoTop: true, pontuacaoFinal: 1.25, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-2', nome: 'Bia', posicao: 2, dentroDoTop: true, pontuacaoFinal: 0.75, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-3', nome: 'Caio', posicao: 2, dentroDoTop: true, pontuacaoFinal: 0.75, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-4', nome: 'Duda', posicao: 4, dentroDoTop: false, pontuacaoFinal: -0.25, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
        { funcionarioId: 'F-5', nome: 'Sem dados', posicao: null, dentroDoTop: false, pontuacaoFinal: null, estadoDados: 'INELEGIVEL_DADOS_INSUFICIENTES', metricasInconclusivas: ['MET-09'] },
      ],
    });
  });

  it('mostra somente o Top calculado pela API e explica métricas, pesos e cobertura', async () => {
    render(<DepartmentRankingPanel mode="manager" period="BIMONTHLY" />);

    expect(await screen.findByText('Ana')).toBeInTheDocument();
    expect(screen.getByText('Bia')).toBeInTheDocument();
    expect(screen.getByText('Caio')).toBeInTheDocument();
    expect(screen.queryByText('Duda')).not.toBeInTheDocument();
    expect(screen.getByText('MET-03 · Tokens por chamada')).toBeInTheDocument();
    expect(screen.getByText('Menor é melhor · Peso 2')).toBeInTheDocument();
    expect(screen.getByText('MET-04 · Taxa de sucesso')).toBeInTheDocument();
    expect(screen.getByText('Maior é melhor · Peso 5')).toBeInTheDocument();
    expect(screen.getByText('MET-09 · Chamadas fora das regras de uso')).toBeInTheDocument();
    expect(screen.getByText('Menor é melhor · Peso 3')).toBeInTheDocument();
    expect(screen.getByText(/Cobertura do ranking: 4 de 5/)).toBeInTheDocument();
    expect(screen.getByText(/1 colaborador\(es\) não aparecem no ranking/)).toBeInTheDocument();
    expect(screen.getByText(/MET-01 · Chamadas de IA aparece apenas como contexto/)).toBeInTheDocument();
    expect(screen.queryByLabelText('Departamento')).not.toBeInTheDocument();
    expect(ranking.getManagerRanking).toHaveBeenCalledWith('BIMONTHLY', expect.any(AbortSignal));
  });

  it('explica a ausência de comparação quando existe somente uma pessoa elegível', async () => {
    vi.mocked(ranking.getManagerRanking).mockResolvedValue({
      formulaVersion: 'ranking-v2-zscore-1',
      periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
      pesos: { met03: 3, met04: 3, met09: 3, configurado: false },
      metricas: [
        { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
        { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
        { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
      ],
      quantidadePosicoes: 1,
      colaboradores: [
        { funcionarioId: 'F-1', nome: 'Única pessoa', posicao: 1, dentroDoTop: true, pontuacaoFinal: 0, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
      ],
    });

    render(<DepartmentRankingPanel mode="manager" period="BIMONTHLY" />);

    expect(await screen.findByText('Única pessoa')).toBeInTheDocument();
    expect(screen.getByText(/único colaborador elegível/)).toBeInTheDocument();
    expect(screen.getByText(/padrão 3 \/ 3 \/ 3/)).toBeInTheDocument();
  });

  it('apresenta o estado vazio quando ninguém possui dados suficientes', async () => {
    vi.mocked(ranking.getManagerRanking).mockResolvedValue({
      formulaVersion: 'ranking-v2-zscore-1',
      periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
      pesos: { met03: 3, met04: 3, met09: 3, configurado: false },
      metricas: [
        { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
        { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
        { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
      ],
      quantidadePosicoes: 0,
      colaboradores: [
        { funcionarioId: 'F-1', nome: 'Sem dados', posicao: null, dentroDoTop: false, pontuacaoFinal: null, estadoDados: 'INELEGIVEL_DADOS_INSUFICIENTES', metricasInconclusivas: ['MET-03'] },
      ],
    });

    render(<DepartmentRankingPanel mode="manager" period="BIMONTHLY" />);

    expect(await screen.findByText(/Ainda não há colaboradores elegíveis/)).toBeInTheDocument();
    expect(screen.getByText(/Cobertura do ranking: 0 de 1/)).toBeInTheDocument();
  });

  it('mantém o erro do ranking visível sem mostrar uma seleção vazia', async () => {
    vi.mocked(ranking.getManagerRanking).mockRejectedValue(new Error('Contrato inválido'));

    render(<DepartmentRankingPanel mode="manager" period="BIMONTHLY" />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar o ranking: Ocorreu um erro inesperado.');
    expect(screen.queryByText('Selecione um departamento para ver o ranking.')).not.toBeInTheDocument();
  });

  it('mantém visível a falha ao carregar departamentos sem confundi-la com seleção vazia', async () => {
    vi.mocked(listDepartments).mockRejectedValue(new Error('Falha ao consultar departamentos'));
    render(<DepartmentRankingPanel mode="company-admin" period="BIMONTHLY" />);

    expect(await screen.findByText(/Não foi possível carregar os departamentos: Ocorreu um erro inesperado/)).toBeInTheDocument();
    expect(screen.queryByText('Selecione um departamento para ver o ranking.')).not.toBeInTheDocument();
  });
});
