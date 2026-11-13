import { apiRequest } from './api';

interface RecurrenceScope {
  empresaId: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  fonte: 'AI_USAGE_LOGS';
  versaoRegra: string;
  minimoChamadas: number;
  cobertura: { chamadasElegiveis: number; chamadasContextualizadas: number };
}

interface RecurrenceSummary {
  contextoId: string;
  titulo: string;
  chamadas: number;
}

export interface RecurrenceList extends RecurrenceScope {
  estado: 'OPORTUNIDADE_DISPONIVEL' | 'NENHUMA_OPORTUNIDADE' | 'DADOS_INSUFICIENTES';
  oportunidades: RecurrenceSummary[];
}

export interface RecurrenceDetail extends RecurrenceScope {
  oportunidade: RecurrenceSummary & {
    evidencias: { registrosConsolidados: number };
    proposta: { tipo: 'SKILL_CORPORATIVA'; acao: string };
    justificativa: string;
    limitacoes: string[];
  };
}

const endpoint = '/api/bff/dashboards/company-admin/recurrence-opportunities';

export function listRecurrenceOpportunities(month: string, signal: AbortSignal) {
  const filters = new URLSearchParams({ period: `${month}-01` });
  return apiRequest<RecurrenceList>(`${endpoint}?${filters}`, { signal });
}

export function getRecurrenceOpportunity(month: string, contextId: string, signal: AbortSignal) {
  const filters = new URLSearchParams({ period: `${month}-01` });
  return apiRequest<RecurrenceDetail>(`${endpoint}/${encodeURIComponent(contextId)}?${filters}`, { signal });
}
