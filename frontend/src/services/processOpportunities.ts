import { apiRequest } from './api';

export type ProcessState = 'REPETICAO_PREDOMINANTE' | 'REPETICAO_PARCIAL_COM_EXCECOES' | 'REPETICAO_PARCIAL'
  | 'DUPLA_CONFERENCIA_OBSERVADA' | 'ROTA_EXCEPCIONAL_OBSERVADA' | 'SEM_PADRAO_OBSERVADO'
  | 'AMOSTRA_INSUFICIENTE' | 'DADOS_INCOMPLETOS' | 'INDISPONIVEL';

export interface ProcessDiagnostic {
  empresaId: string;
  processoId: string;
  processo: string | null;
  estado: ProcessState;
  fonte: { tipo: 'SYNTHETIC_DEMONSTRATION'; versao: string; sha256Eventos: string;
    versaoRegras: string; minimoCasos: number } | null;
  evidencias: {
    casos: number;
    casosComSequenciaValida: number;
    casosComDuracaoValida: number;
    eventosIncompletos: number;
    atividadeRecorrente: string | null;
    casosComRepeticao: number | null;
    casosComRotaExcepcional: number | null;
    casosComDuplaConferencia: number | null;
    variantes: { casos: number; etapas: { atividade: string; papel: string }[] }[];
  } | null;
  proposta: { acao: string; hipotese: string; experimento: string; metrica: string; restricao: string } | null;
}

export function getProcessDiagnostic(signal: AbortSignal) {
  return apiRequest<ProcessDiagnostic>('/api/bff/dashboards/company-admin/process-opportunities', { signal });
}
