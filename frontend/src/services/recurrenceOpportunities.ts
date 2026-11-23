import { apiRequest } from './api';

export interface RecurrenceSummary {
  contextoId: string;
  titulo: string;
  chamadas: number;
}

interface RecurrenceScope {
  empresaId: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  fonte: 'AI_USAGE_LOGS';
  versaoRegra: string;
  minimoChamadas: number;
  origemLimiar: 'PADRAO' | 'CONFIGURADO';
  cobertura: { chamadasElegiveis: number; chamadasContextualizadas: number };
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

const base = '/api/bff/dashboards/company-admin/recurrence-opportunities';

export function getRecurrenceOpportunities(month: string, signal: AbortSignal) {
  return apiRequest<RecurrenceList>(`${base}?period=${month}-01`, { signal });
}

export function getRecurrenceDetail(contextId: string, month: string, signal: AbortSignal) {
  return apiRequest<RecurrenceDetail>(`${base}/${encodeURIComponent(contextId)}?period=${month}-01`, { signal });
}
