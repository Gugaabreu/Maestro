import { apiRequest } from './api';
import type { ProfileDashboard } from './aiProfiles';

export interface AiRecommendation {
  origem: 'ML' | 'DETERMINISTICA';
  regra_id: string;
  regra_versao: string;
  prioridade: number;
  profile_id: string | null;
  model_version: string | null;
  acao: string;
  justificativa: string;
  evidencias: {
    chave: string;
    fonte: string;
    valor: string | number;
    unidade: string | null;
    versao: string;
    cobertura: { total: number; comDadosObrigatorios: number; percentual: number; completa: boolean; observacao: string } | null;
  }[];
  limitacao: string;
}

export interface AiRecommendations {
  company_id: string;
  period: string;
  estado_ml: 'DISPONIVEL' | 'SEM_ACAO_ELEGIVEL' | 'INDISPONIVEL';
  estado_finops?: 'CONCLUSIVO' | 'INCONCLUSIVO';
  acoes: AiRecommendation[];
}

export function getAiRecommendations(mode: ProfileDashboard, companyId: string, month: string, signal: AbortSignal) {
  const params = new URLSearchParams();
  if (mode === 'platform-admin') params.set('companyId', companyId);
  if (month) params.set('period', `${month}-01`);
  return apiRequest<AiRecommendations>(`/api/bff/dashboards/${mode}/ai-recommendations${params.size ? `?${params}` : ''}`, { signal });
}
