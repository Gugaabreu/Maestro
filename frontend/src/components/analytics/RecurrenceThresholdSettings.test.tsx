import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/api';
import * as ranking from '../../services/ranking';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { RecurrenceThresholdSettings } from './RecurrenceThresholdSettings';

vi.mock('../../services/ranking');

const configuracaoPadrao: ranking.RecurrenceSettings = {
  minimoChamadas: 10,
  custoCriacaoSolucaoUsd: null,
  reducaoEsperadaPercentual: null,
  configurado: false,
};

const simulacaoSemPreco: ranking.RecurrenceSimulation = {
  periodo: { inicioInclusivo: '2026-07-01T00:00:00Z', fimExclusivo: '2026-08-01T00:00:00Z' },
  minimoChamadas: 10,
  contextosAtivados: 20,
  chamadasNosContextos: 249291,
  custoAtualEstimadoUsd: null,
  reducaoPotencialUsd: null,
  custoCriacaoTotalUsd: null,
  saldoEstimadoUsd: null,
  estadoEconomico: 'PRECOS_OU_TOKENS_INCOMPLETOS',
};

beforeEach(() => {
  vi.resetAllMocks();
  useAnalysisFilters.setState({ referenceMonth: '2026-07' });
  vi.mocked(ranking.getRecurrenceSettings).mockResolvedValue(configuracaoPadrao);
  vi.mocked(ranking.simulateRecurrence).mockResolvedValue(simulacaoSemPreco);
  vi.mocked(ranking.saveRecurrenceSettings).mockResolvedValue({
    ...configuracaoPadrao,
    minimoChamadas: 25,
    custoCriacaoSolucaoUsd: 6,
    reducaoEsperadaPercentual: 20,
    configurado: true,
  });
});

it('mostra o limiar vigente e a sua origem depois de carregar', async () => {
  render(<RecurrenceThresholdSettings />);
  expect(await screen.findByText('10 pedidos')).toBeInTheDocument();
  expect(screen.getByText('no padrão do sistema')).toBeInTheDocument();
  expect(screen.getByLabelText(/Pedidos para ativar/)).toHaveValue(10);
});

it('simula o limiar digitado e explica por que o custo fica indisponivel', async () => {
  render(<RecurrenceThresholdSettings />);
  await screen.findByText('10 pedidos');

  expect(await screen.findByText('249.291')).toBeInTheDocument();
  expect(screen.getByText('20')).toBeInTheDocument();
  expect(screen.getByText(/não tem preço de entrada ou de saída no catálogo/)).toBeInTheDocument();
  expect(screen.queryByText(/Saldo estimado/)).not.toBeInTheDocument();
  await waitFor(() => expect(ranking.simulateRecurrence).toHaveBeenCalledWith('2026-07-01', {
    minimoChamadas: 10, custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null,
  }));
});

it('exibe os valores financeiros quando o backend os devolve', async () => {
  vi.mocked(ranking.simulateRecurrence).mockResolvedValue({
    ...simulacaoSemPreco,
    custoAtualEstimadoUsd: 21.5,
    reducaoPotencialUsd: 4.3,
    custoCriacaoTotalUsd: 120,
    saldoEstimadoUsd: -115.7,
    estadoEconomico: 'DISPONIVEL',
  });
  render(<RecurrenceThresholdSettings />);
  await screen.findByText('10 pedidos');

  expect(await screen.findByText('Saldo estimado')).toBeInTheDocument();
  expect(screen.getByText('US$ -115,70')).toBeInTheDocument();
  expect(screen.getByText(/não são faturamento nem economia realizada/i)).toBeInTheDocument();
});

it('bloqueia o salvamento e nao simula quando o limiar esta fora da faixa', async () => {
  render(<RecurrenceThresholdSettings />);
  await screen.findByText('10 pedidos');
  vi.mocked(ranking.simulateRecurrence).mockClear();

  fireEvent.change(screen.getByLabelText(/Pedidos para ativar/), { target: { value: '0' } });

  expect(await screen.findByText(/O limiar deve ser um número inteiro de 1 a 100.000 pedidos/)).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Salvar configuração/ })).toBeDisabled();
  expect(ranking.simulateRecurrence).not.toHaveBeenCalled();
});

it('recusa custo zero e redução fora da faixa ou fracionária', async () => {
  render(<RecurrenceThresholdSettings />);
  await screen.findByText('10 pedidos');

  fireEvent.change(screen.getByLabelText(/Redução esperada por pedido/), { target: { value: '0' } });
  expect(await screen.findByText(/A redução esperada deve ser um número inteiro de 1% a 99%/)).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText(/Redução esperada por pedido/), { target: { value: '100' } });
  expect(await screen.findByText(/A redução esperada deve ser um número inteiro de 1% a 99%/)).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText(/Redução esperada por pedido/), { target: { value: '1.5' } });
  expect(await screen.findByText(/A redução esperada deve ser um número inteiro de 1% a 99%/)).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText(/Custo de criar a solução/), { target: { value: '0' } });
  expect(await screen.findByText(/O custo de criação da solução deve ser maior que zero/)).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText(/Redução esperada por pedido/), { target: { value: '' } });
  fireEvent.change(screen.getByLabelText(/Custo de criar a solução/), { target: { value: '1' } });
  await waitFor(() => expect(screen.queryByText(/O custo de criação da solução deve ser maior que zero/)).not.toBeInTheDocument());
  expect(screen.getByRole('button', { name: /Salvar configuração/ })).toBeEnabled();
});

it('salva o limiar digitado e avisa que as recomendacoes passam a usar o novo valor', async () => {
  render(<RecurrenceThresholdSettings />);
  await screen.findByText('10 pedidos');

  fireEvent.change(screen.getByLabelText(/Pedidos para ativar/), { target: { value: '25' } });
  fireEvent.change(screen.getByLabelText(/Custo de criar a solução/), { target: { value: '6' } });
  fireEvent.change(screen.getByLabelText(/Redução esperada por pedido/), { target: { value: '20' } });
  fireEvent.click(screen.getByRole('button', { name: /Salvar configuração/ }));

  expect(await screen.findByText(/passa a usar 25 pedidos como limiar/)).toBeInTheDocument();
  expect(ranking.saveRecurrenceSettings).toHaveBeenCalledWith({
    minimoChamadas: 25, custoCriacaoSolucaoUsd: 6, reducaoEsperadaPercentual: 20,
  });
  expect(screen.getByLabelText(/Custo de criar a solução/)).toHaveValue(6);
  expect(screen.getByLabelText(/Redução esperada por pedido/)).toHaveValue(20);
});

it('desativa os controles quando a carga da configuracao falha', async () => {
  vi.mocked(ranking.getRecurrenceSettings).mockRejectedValue(new ApiError('Acesso negado', 403));
  render(<RecurrenceThresholdSettings />);

  expect(await screen.findByRole('alert')).toHaveTextContent(/não tem permissão/);
  expect(screen.getByRole('button', { name: /Salvar configuração/ })).toBeDisabled();
  expect(screen.getByLabelText(/Pedidos para ativar/)).toBeDisabled();
  expect(ranking.simulateRecurrence).not.toHaveBeenCalled();
});
