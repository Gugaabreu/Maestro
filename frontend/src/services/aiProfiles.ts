import { apiRequest } from './api';

export type ProfileDashboard = 'collaborator' | 'manager' | 'company-admin' | 'platform-admin';

export interface AiUsageInference {
  model_version: string;
  profile_status: 'ELIGIBLE' | 'INSUFFICIENT_HISTORY' | 'NO_OBSERVED_USAGE' | 'EMPLOYMENT_STATUS_UNDATED';
  usage_evidence_band: string;
  profile_id: string | null;
  profile_name: string | null;
  tokens_per_request_3m: number | null;
  distinct_tools_3m: number | null;
  success_rate_3m: number | null;
  /** Só existe na geração por eixos; a geração k-means não envia o campo. */
  profile_instrument?: string | null;
  active_days_3m?: number | null;
  /** Cortes da empresa no período: a fronteira entre os dois lados de cada eixo. */
  tokens_per_request_3m_boundary?: number | null;
  active_days_3m_boundary?: number | null;
}

/** Perfis da geração por eixos: pedidos longos/curtos × uso distribuído/concentrado. */
export const AXES_PROFILE_IDS = ['BL', 'BR', 'EL', 'ER'] as const;

// Os instrumentos são nomes de apresentação: nenhum perfil vale mais que outro.
const profileInstruments: Record<string, string> = {
  ER: 'Violoncelo', EL: 'Harpa', BR: 'Violino', BL: 'Flauta',
};

const profileTitles: Record<string, string> = {
  P01: 'Uso intensivo e focado',
  P02: 'Uso diversificado, com menos tokens por chamada',
};

export function isAxesProfile(profileId: string | null | undefined) {
  return AXES_PROFILE_IDS.some((id) => id === profileId);
}

export function profileInstrument(profileId: string | null | undefined, sent?: string | null) {
  return sent ?? (profileId ? profileInstruments[profileId] ?? null : null);
}

/** Título curto do perfil: o instrumento na geração por eixos, a síntese na k-means. */
export function profileTitle(profileId: string | null | undefined, fallback: string | null = null) {
  if (!profileId) return fallback;
  return profileInstruments[profileId] ?? profileTitles[profileId] ?? fallback;
}

interface ProfileDistributionGroup {
  sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION' | 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION';
  profile_id: string | null;
  profile_name: string | null;
  eligible_count: number | null;
  profile_count: number | null;
  profile_share: number | null;
}

export interface MajorityProfile {
  status: 'DISPONIVEL' | 'EMPATE' | 'SEM_PERFIS_ELEGIVEIS';
  profile_id: string | null;
  profile_name: string | null;
  profile_share: number | null;
  profile_count: number | null;
  eligible_count: number | null;
  rule_id: string | null;
  action: string | null;
  rationale: string | null;
}

export type AiUsageProfileSnapshot = { company_id: string; period: string } & (
  { employee_id: string; resultado: AiUsageInference | null }
  | { department_id?: string; model_version: string | null; distribution: ProfileDistributionGroup[] | null; majority?: MajorityProfile | null }
);

export function getAiUsageProfile(mode: ProfileDashboard, companyId: string, month: string, signal: AbortSignal) {
  const params = new URLSearchParams();
  if (mode === 'platform-admin') params.set('companyId', companyId);
  if (month) params.set('period', `${month}-01`);
  const query = params.size ? `?${params}` : '';
  return apiRequest<AiUsageProfileSnapshot>(`/api/bff/dashboards/${mode}/ai-profiles${query}`, { signal });
}
