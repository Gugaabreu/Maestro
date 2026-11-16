import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getTaskOutcomes, type TaskOutcomeRow } from '../../services/taskOutcomes';
import { TaskOutcomesPanel } from './TaskOutcomesPanel';

vi.mock('../../services/taskOutcomes', () => ({ getTaskOutcomes: vi.fn() }));

it('mostra a variação observada com cobertura e inclui o tempo de rejeições', async () => {
  const base: TaskOutcomeRow = {
    colaboradorId: 'E1', colaboradorNome: 'Ana', departamentoId: 'D1',
    tipoTarefa: 'RELATORIO_ANALITICO', complexidade: 'COMPLEXA',
    comIa: false, origem: 'DEMONSTRACAO_SINTETICA', tarefas: 2,
    aprovadas: 1, minutosTotais: 80, minutosPorAprovada: 30,
    tokensPorAprovada: null,
  };
  vi.mocked(getTaskOutcomes).mockResolvedValue({ mes: '2026-04', estado: 'DISPONIVEL', linhas: [
    base,
    { ...base, comIa: true, tarefas: 1, minutosTotais: 40, minutosPorAprovada: 40, tokensPorAprovada: 120 },
    { ...base, colaboradorId: 'E2', colaboradorNome: 'Bia', comIa: true, tarefas: 1, minutosTotais: 20 },
  ] });

  render(<TaskOutcomesPanel companyId="C01" departmentId="D1" referenceMonth="2026-04" months={1} />);

  expect(await screen.findByText('50% menos tempo')).toBeInTheDocument();
  expect(screen.getByText(/1 par comparável · 3 tarefa\(s\) incluída\(s\) · 1 tarefa\(s\) fora da comparação/)).toBeInTheDocument();
  expect(screen.getByText(/Sem IA: 80 min · Com IA: 40 min/)).toBeInTheDocument();
  expect(screen.getByText(/Fonte: demonstração/)).toBeInTheDocument();
  expect(getTaskOutcomes).toHaveBeenCalledWith('C01', '2026-04', '2026-04', expect.any(AbortSignal));
});
