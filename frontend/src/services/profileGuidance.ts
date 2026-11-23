import { apiRequest } from './api';

export type ProfileLessonSuggestion = {
  lesson_code: string;
  title: string;
  rationale: string;
  source: 'REGRA_CATALOGO' | 'ORIENTACAO_GERAL';
  base: 'MODELO_ML' | 'SEM_PERFIL';
  rule: string;
  evidence: string | null;
};

export type ProfileGuidance = {
  period: string;
  profile_status: string;
  profile_id: string | null;
  profile_name: string | null;
  model_version: string | null;
  previous_profile_id: string | null;
  comparison_status: 'PERFIL_ALTERADO' | 'MANTEVE_PERFIL' | 'SEM_COMPARACAO';
  suggestions: ProfileLessonSuggestion[];
};

export function getProfileGuidance(companyId: string, month: string, signal?: AbortSignal) {
  const query = month ? `?period=${encodeURIComponent(`${month}-01`)}` : '';
  return apiRequest<ProfileGuidance>(`/api/v1/empresas/${encodeURIComponent(companyId)}/perfil-uso/guia${query}`, { signal });
}

