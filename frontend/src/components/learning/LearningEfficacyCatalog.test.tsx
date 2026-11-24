import { render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import * as aprendizado from '../../services/aprendizado';
import { LearningEfficacyCatalog } from './LearningEfficacyCatalog';

vi.mock('../../services/aprendizado');

beforeEach(() => {
  vi.resetAllMocks();
  const base = {
    alcance: { oferecidas: 5, iniciadas: 5, concluidas: 5, denominador: 5, suprimida: false },
    utilidade: { valor: 4.5, denominador: 5, suprimida: false, significado: 'Utilidade.' },
    desafio: { valor: 80, denominador: 5, suprimida: false, significado: 'Desafio.' },
    taxaSucesso: { valorAnterior: 70, valorPosterior: 80, variacaoPercentual: 14.29, denominador: 5, suprimida: false, significado: 'Sucesso.' },
    tokensPorChamada: { valorAnterior: 100, valorPosterior: 90, variacaoPercentual: -10, denominador: 5, suprimida: false, significado: 'Tokens.' },
    evidencia: 'Evidência agregada.', recomendacao: 'Recomendação separada.', papel: 'MANAGER' as const, origem: 'CURADA' as const, demonstracao: false,
  };
  vi.mocked(aprendizado.consultarCatalogoEficacia).mockResolvedValue({
    inicio: '2026-08-01', fim: '2026-11-01', escopo: 'DEPARTAMENTO', escopoId: 'D01',
    amostraMinima: 5, ressalvaCausalidade: 'Correlação não prova causa.',
    licoes: [
      { ...base, licaoId: '1', codigo: 'ML-01', titulo: 'Lição ajudou', versao: 'v1', classificacao: 'AJUDOU', demonstracao: true },
      { ...base, licaoId: '2', codigo: 'ML-02', titulo: 'Lição inconclusiva', versao: 'v2', classificacao: 'SEM_EVIDENCIA',
        alcance: { oferecidas: null, iniciadas: null, concluidas: null, denominador: null, suprimida: true },
        utilidade: { valor: null, denominador: null, suprimida: true, significado: 'Utilidade.' } },
      { ...base, licaoId: '3', codigo: 'ML-03', titulo: 'Lição não ajudou', versao: 'v3', classificacao: 'NAO_AJUDOU' },
    ],
  });
});

it('mostra os três estados, versões e supressão sem revelar contagens pequenas', async () => {
  render(<LearningEfficacyCatalog inicio="2026-08-01" fim="2026-11-01" />);
  expect(await screen.findByText('Lição ajudou')).toBeInTheDocument();
  expect(screen.getByText('Ajudou')).toBeInTheDocument();
  expect(screen.getByText('Sem evidência')).toBeInTheDocument();
  expect(screen.getByText('Não ajudou')).toBeInTheDocument();
  expect(screen.getByText(/ML-02 · versão v2/)).toBeInTheDocument();
  expect(screen.getByText('Contagens suprimidas (grupo menor que 5)')).toBeInTheDocument();
  expect(screen.queryByText(/n=4/)).not.toBeInTheDocument();
  expect(screen.getAllByText(/Correlação não prova causa/)).toHaveLength(1);
  expect(screen.getByText(/fim exclusivo/)).toBeInTheDocument();
  expect(screen.getByText('Dados sintéticos de demonstração')).toBeInTheDocument();
  expect(screen.getAllByText(/Gestor · Curada/)).toHaveLength(3);
  expect(screen.getAllByText(/5 oferecidas · 5 iniciadas · 5 concluídas \(n=5\)/)).toHaveLength(2);
  expect(screen.getAllByText('Utilidade.')).toHaveLength(3);
  expect(screen.getAllByText('Desafio.')).toHaveLength(3);
  expect(screen.getAllByText('Sucesso.')).toHaveLength(3);
  expect(screen.getAllByText('Tokens.')).toHaveLength(3);
});

it('renderiza separadamente dados reais e demonstrativos da mesma lição', async () => {
  const resposta = await vi.mocked(aprendizado.consultarCatalogoEficacia)('2026-08-01', '2026-11-01');
  vi.mocked(aprendizado.consultarCatalogoEficacia).mockResolvedValue({
    ...resposta,
    licoes: [resposta.licoes[0], { ...resposta.licoes[0], demonstracao: false }],
  });
  render(<LearningEfficacyCatalog inicio="2026-08-01" fim="2026-11-01" />);
  expect(await screen.findAllByText('Lição ajudou')).toHaveLength(2);
  expect(screen.getAllByText('Dados sintéticos de demonstração')).toHaveLength(1);
});

it('recupera a consulta quando o período muda após uma falha', async () => {
  const resposta = await vi.mocked(aprendizado.consultarCatalogoEficacia)('2026-08-01', '2026-11-01');
  vi.mocked(aprendizado.consultarCatalogoEficacia)
    .mockRejectedValueOnce(new Error('indisponível'))
    .mockResolvedValueOnce(resposta);
  const tela = render(<LearningEfficacyCatalog inicio="2026-08-01" fim="2026-11-01" />);
  expect(await screen.findByRole('alert')).toBeInTheDocument();
  tela.rerender(<LearningEfficacyCatalog inicio="2026-09-01" fim="2026-12-01" />);
  expect(await screen.findByText('Lição ajudou')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
