import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getPersonalTaskOutcomes, type PersonalTaskOutcome } from '../../services/taskOutcomes';
import { PersonalTaskTimePanel } from './PersonalTaskTimePanel';

vi.mock('../../services/taskOutcomes', () => ({ getPersonalTaskOutcomes: vi.fn() }));

it('compara medianas pessoais do mesmo tipo e mostra o tamanho da amostra', async () => {
  const base: PersonalTaskOutcome = {
    tipoTarefa: 'RELATORIO_ANALITICO', complexidade: 'INTERMEDIARIA',
    origem: 'DEMONSTRACAO_SINTETICA', aprovada: true, comIa: false, minutos: 117,
  };
  vi.mocked(getPersonalTaskOutcomes).mockResolvedValue({ estado: 'DISPONIVEL', tarefas: [
    { ...base, minutos: 117 }, { ...base, minutos: 129 }, { ...base, minutos: 141 },
    { ...base, comIa: true, minutos: 68 }, { ...base, comIa: true, minutos: 76 },
    { ...base, comIa: true, minutos: 84 },
    { ...base, tipoTarefa: 'VALIDACAO_DE_DADOS', comIa: true, minutos: 1 },
  ] });

  render(<PersonalTaskTimePanel companyId="C01" startMonth="2026-04" endMonth="2026-04" />);

  expect(await screen.findByText('53min a menos por entrega com IA')).toBeInTheDocument();
  expect(screen.getByText('2h 09min')).toBeInTheDocument();
  expect(screen.getByText('1h 16min')).toBeInTheDocument();
  expect(screen.getAllByText(/3 aprovada\(s\) de 3 tarefa\(s\)/)).toHaveLength(2);
  expect(getPersonalTaskOutcomes).toHaveBeenCalledWith('C01', '2026-04', '2026-04', expect.any(AbortSignal));
});
