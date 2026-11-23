import { ApiError, apiRequest } from './api';
import type { DashboardPeriod } from './dashboards';

export interface RankingWeights {
  met03: number;
  met04: number;
  met09: number;
  configurado: boolean;
}

export interface RankingPerson {
  funcionarioId: string;
  nome: string | null;
  posicao: number | null;
  dentroDoTop: boolean;
  pontuacaoFinal: number | null;
  estadoDados: 'ELEGIVEL' | 'INELEGIVEL_DADOS_INSUFICIENTES';
  metricasInconclusivas: string[];
}

export interface DepartmentRanking {
  formulaVersion: string;
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  pesos: RankingWeights;
  metricas: Array<{ metricId: string; unidade: string; direcao: 'MAIOR_MELHOR' | 'MENOR_MELHOR' }>;
  quantidadePosicoes: number;
  colaboradores: RankingPerson[];
}

export type RankingWeightsRequest = Pick<RankingWeights, 'met03' | 'met04' | 'met09'>;

const rankedMetricIds = ['MET-03', 'MET-04', 'MET-09'] as const;
const rankedMetricIdSet = new Set<string>(rankedMetricIds);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

function parseWeights(value: unknown): RankingWeights | null {
  if (!isRecord(value)
    || !Number.isInteger(value.met03) || (value.met03 as number) < 1 || (value.met03 as number) > 5
    || !Number.isInteger(value.met04) || (value.met04 as number) < 1 || (value.met04 as number) > 5
    || !Number.isInteger(value.met09) || (value.met09 as number) < 1 || (value.met09 as number) > 5
    || typeof value.configurado !== 'boolean') return null;
  return {
    met03: value.met03 as number,
    met04: value.met04 as number,
    met09: value.met09 as number,
    configurado: value.configurado,
  };
}

export function parseRankingData(payload: unknown): DepartmentRanking {
  if (!isRecord(payload) || typeof payload.formulaVersion !== 'string' || !isRecord(payload.periodo)
    || !Array.isArray(payload.metricas) || !Array.isArray(payload.colaboradores)
    || !Number.isInteger(payload.quantidadePosicoes) || (payload.quantidadePosicoes as number) < 0) {
    throw new ApiError('A API retornou um contrato de ranking inválido.', 502, payload);
  }

  const inicio = payload.periodo.inicioInclusivo;
  const fim = payload.periodo.fimExclusivo;
  const pesos = parseWeights(payload.pesos);
  if (typeof inicio !== 'string' || typeof fim !== 'string'
    || Number.isNaN(Date.parse(inicio)) || Number.isNaN(Date.parse(fim))
    || Date.parse(inicio) >= Date.parse(fim) || !pesos) {
    throw new ApiError('A API retornou um contrato de ranking inválido.', 502, payload);
  }

  const metricas = payload.metricas.map((value) => {
    if (!isRecord(value) || typeof value.metricId !== 'string' || !rankedMetricIdSet.has(value.metricId)
      || typeof value.unidade !== 'string'
      || (value.direcao !== 'MAIOR_MELHOR' && value.direcao !== 'MENOR_MELHOR')) return null;
    return { metricId: value.metricId, unidade: value.unidade, direcao: value.direcao };
  });
  if (metricas.some((value) => value === null)
    || metricas.length !== rankedMetricIds.length
    || new Set(metricas.map((value) => value?.metricId)).size !== rankedMetricIds.length) {
    throw new ApiError('A API retornou um contrato de ranking inválido.', 502, payload);
  }

  const colaboradores = payload.colaboradores.map((value) => {
    if (!isRecord(value) || typeof value.funcionarioId !== 'string' || value.funcionarioId.length === 0
      || !(value.nome === null || typeof value.nome === 'string')
      || !(value.posicao === null || (Number.isInteger(value.posicao) && (value.posicao as number) > 0))
      || typeof value.dentroDoTop !== 'boolean'
      || !(value.pontuacaoFinal === null || isFiniteNumber(value.pontuacaoFinal))
      || (value.estadoDados !== 'ELEGIVEL' && value.estadoDados !== 'INELEGIVEL_DADOS_INSUFICIENTES')
      || !Array.isArray(value.metricasInconclusivas)
      || value.metricasInconclusivas.some((id) => typeof id !== 'string' || !rankedMetricIdSet.has(id))) return null;
    const elegivel = value.estadoDados === 'ELEGIVEL';
    if ((elegivel && (value.posicao === null || value.pontuacaoFinal === null || value.metricasInconclusivas.length > 0))
      || (!elegivel && (value.posicao !== null || value.pontuacaoFinal !== null || value.dentroDoTop))) return null;
    return {
      funcionarioId: value.funcionarioId,
      nome: value.nome,
      posicao: value.posicao,
      dentroDoTop: value.dentroDoTop,
      pontuacaoFinal: value.pontuacaoFinal,
      estadoDados: value.estadoDados,
      metricasInconclusivas: [...value.metricasInconclusivas],
    } as RankingPerson;
  });
  if (colaboradores.some((value) => value === null)) {
    throw new ApiError('A API retornou um contrato de ranking inválido.', 502, payload);
  }

  return {
    formulaVersion: payload.formulaVersion,
    periodo: { inicioInclusivo: inicio, fimExclusivo: fim },
    pesos,
    metricas: metricas as DepartmentRanking['metricas'],
    quantidadePosicoes: payload.quantidadePosicoes as number,
    colaboradores: colaboradores as RankingPerson[],
  };
}

async function parseRankingResponse(response: Response) {
  const payload: unknown = await response.json();
  return response.ok ? parseRankingData(payload) : payload;
}

async function parseWeightsResponse(response: Response) {
  const payload: unknown = await response.json();
  if (!response.ok) return payload;
  const weights = parseWeights(payload);
  if (!weights) throw new ApiError('A API retornou um contrato de pesos inválido.', 502, payload);
  return weights;
}

function query(period: DashboardPeriod, departmentId?: string, referenceMonth?: string) {
  const params = new URLSearchParams({ period });
  if (referenceMonth) params.set('referenceMonth', referenceMonth);
  if (departmentId) params.set('departmentId', departmentId);
  return params.toString();
}

export function getManagerRanking(period: DashboardPeriod, signal?: AbortSignal, referenceMonth?: string) {
  return apiRequest<DepartmentRanking>(`/api/bff/ranking/manager?${query(period, undefined, referenceMonth)}`, { signal, parseResponse: parseRankingResponse });
}

export function getCompanyAdminRanking(period: DashboardPeriod, departmentId: string, signal?: AbortSignal, referenceMonth?: string) {
  return apiRequest<DepartmentRanking>(`/api/bff/ranking/company-admin?${query(period, departmentId, referenceMonth)}`, { signal, parseResponse: parseRankingResponse });
}

export function getRankingWeights(signal?: AbortSignal) {
  return apiRequest<RankingWeights>('/api/bff/ranking/company-admin/weights', { signal, parseResponse: parseWeightsResponse });
}

export function saveRankingWeights(weights: RankingWeightsRequest) {
  return apiRequest<RankingWeights>('/api/bff/ranking/company-admin/weights', {
    method: 'PUT', body: JSON.stringify(weights), parseResponse: parseWeightsResponse,
  });
}

export interface RecurrenceSettings {
  minimoChamadas: number;
  custoCriacaoSolucaoUsd: number | null;
  reducaoEsperadaPercentual: number | null;
  configurado: boolean;
}

export function getRecurrenceSettings(signal?: AbortSignal) {
  return apiRequest<RecurrenceSettings>('/api/bff/ranking/company-admin/recurrence-settings', { signal });
}

export function saveRecurrenceSettings(settings: Omit<RecurrenceSettings, 'configurado'>) {
  return apiRequest<RecurrenceSettings>('/api/bff/ranking/company-admin/recurrence-settings', {
    method: 'PUT', body: JSON.stringify(settings),
  });
}

export interface RecurrenceSimulation {
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  minimoChamadas: number;
  contextosAtivados: number;
  chamadasNosContextos: number;
  custoAtualEstimadoUsd: number | null;
  reducaoPotencialUsd: number | null;
  custoCriacaoTotalUsd: number | null;
  saldoEstimadoUsd: number | null;
  estadoEconomico: 'DISPONIVEL' | 'SEM_CONTEXTOS_ATIVADOS' | 'PREMISSAS_INCOMPLETAS' | 'PRECOS_OU_TOKENS_INCOMPLETOS';
}

export function simulateRecurrence(period: string, settings: {
  minimoChamadas: number; custoCriacaoSolucaoUsd: number | null; reducaoEsperadaPercentual: number | null;
}) {
  return apiRequest<RecurrenceSimulation>(`/api/bff/ranking/company-admin/recurrence-simulation?period=${encodeURIComponent(period)}`, {
    method: 'POST', body: JSON.stringify(settings),
  });
}
