import { apiRequest } from './api';

export interface TaskOutcomeRow {
  colaboradorId: string;
  colaboradorNome: string;
  departamentoId: string;
  tipoTarefa: string;
  complexidade: string;
  comIa: boolean;
  origem: 'INTEGRACAO' | 'DEMONSTRACAO_SINTETICA';
  tarefas: number;
  aprovadas: number;
  minutosTotais: number;
  minutosPorAprovada: number | null;
  tokensPorAprovada: number | null;
}

export interface TaskOutcomes {
  mes: string | null;
  estado: 'DISPONIVEL' | 'SEM_DADOS';
  linhas: TaskOutcomeRow[];
}

export function getTaskOutcomes(companyId: string, startMonth: string, endMonth: string, signal: AbortSignal) {
  const query = `?inicio=${encodeURIComponent(startMonth)}&fim=${encodeURIComponent(endMonth)}`;
  return apiRequest<TaskOutcomes>(`/api/v1/empresas/${encodeURIComponent(companyId)}/resultados-tarefas${query}`, { signal });
}

export interface PersonalTaskOutcome {
  tipoTarefa: string;
  complexidade: string;
  origem: 'INTEGRACAO' | 'DEMONSTRACAO_SINTETICA';
  minutos: number;
  aprovada: boolean;
  comIa: boolean;
}

export interface PersonalTaskOutcomes {
  estado: 'DISPONIVEL' | 'SEM_DADOS';
  tarefas: PersonalTaskOutcome[];
}

export function getPersonalTaskOutcomes(companyId: string, startMonth: string, endMonth: string, signal: AbortSignal) {
  const query = new URLSearchParams({ inicio: startMonth, fim: endMonth });
  return apiRequest<PersonalTaskOutcomes>(
    `/api/v1/empresas/${encodeURIComponent(companyId)}/resultados-tarefas/me?${query}`, { signal },
  );
}
