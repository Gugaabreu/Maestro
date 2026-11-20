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
