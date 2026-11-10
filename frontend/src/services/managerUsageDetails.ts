import { apiRequest } from './api';
export interface ManagerUsageDetails {
  departamentoId: string;
  porHora: Array<{ dia: string; hora: number; tokens: number | null; registrosSemTokens: number }>;
  modelos: Array<{ ferramentaId: string; ferramentaNome: string; modeloId: string; modeloNome: string; chamadas: number }>;
  chamadasMensais: Array<{ mes: string; chamadas: number }>;
  foraPolitica: Array<{ mes: string; tokensForaPolitica: number | null; chamadas: number; chamadasForaPolitica: number; classificacaoCompleta: boolean }>;
}
export function getManagerUsageDetails(companyId: string, inicio: string, fim: string, signal?: AbortSignal) {
  const query = new URLSearchParams({ inicio, fim });
  return apiRequest<ManagerUsageDetails>(`/api/v1/empresas/${encodeURIComponent(companyId)}/gerencia/detalhes-uso?${query}`, { signal });
}
