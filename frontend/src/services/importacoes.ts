import { apiRequest } from './api';

export type ImportStatus =
  | 'EM_PROCESSAMENTO' | 'PRONTO' | 'COM_ERROS' | 'CONFIRMADO'
  | 'CANCELADO' | 'DUPLICADO' | 'FALHOU';

export interface ImportAttempt {
  id: string;
  empresaId: string;
  usuarioId: string;
  loteId: string | null;
  nomeArquivo: string;
  nomeArquivoVerificado: boolean;
  tipoArquivo: string | null;
  versaoEsquema: string | null;
  versaoProcessamento: number | null;
  status: ImportStatus;
  codigoFalha: string | null;
  iniciadaEm: string;
  finalizadaEm: string | null;
  total: number;
  aceitos: number;
  rejeitados: number;
  corrigidos: number;
  pendentes: number;
  cancelados: number;
  contagemCorrigidosCompleta: boolean;
}

export interface ImportAttemptPage {
  itens: ImportAttempt[];
  pagina: number;
  tamanho: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface ImportReport {
  empresaId: string;
  inicio: string;
  fim: string;
  tentativas: number;
  total: number;
  aceitos: number;
  rejeitados: number;
  corrigidos: number;
  pendentes: number;
  cancelados: number;
  tentativasContagemCorrigidosIncompleta: number;
}

export interface ImportBatch {
  id: string;
  empresaId: string;
  nomeArquivo: string;
  tipoArquivo: string;
  versaoEsquema: string;
  versaoProcessamento: number;
  loteAnteriorId: string | null;
  loteDuplicadoDeId: string | null;
  status: Exclude<ImportStatus, 'EM_PROCESSAMENTO' | 'FALHOU'>;
  totalLinhas: number;
  linhasValidas: number;
  linhasInvalidas: number;
  criadoEm: string;
  confirmadoEm: string | null;
  canceladoEm: string | null;
}

export interface PreviewLine {
  numero: number;
  valida: boolean;
  erro: string | null;
  dados: Record<string, unknown> | null;
}

export interface ImportPreview {
  loteId: string;
  status: ImportBatch['status'];
  linhas: PreviewLine[];
  pagina: number;
  tamanho: number;
  totalElementos: number;
  totalPaginas: number;
}

function tenantParams(companyId: string) {
  return new URLSearchParams({ empresaId: companyId });
}

export function listImportAttempts(companyId: string, page = 0, size = 20, signal?: AbortSignal) {
  const params = tenantParams(companyId);
  params.set('pagina', String(page));
  params.set('tamanho', String(size));
  return apiRequest<ImportAttemptPage>(`/api/v1/importacoes/tentativas?${params}`, { signal });
}

export function getImportReport(companyId: string, start: string, end: string, signal?: AbortSignal) {
  const params = tenantParams(companyId);
  params.set('inicio', start);
  params.set('fim', end);
  return apiRequest<ImportReport>(`/api/v1/importacoes/relatorio?${params}`, { signal });
}

export function getImportBatch(companyId: string, batchId: string, signal?: AbortSignal) {
  const params = tenantParams(companyId);
  return apiRequest<ImportBatch>(`/api/v1/importacoes/${encodeURIComponent(batchId)}?${params}`, { signal });
}

export function getImportPreview(companyId: string, batchId: string, signal?: AbortSignal) {
  const params = tenantParams(companyId);
  params.set('pagina', '0');
  params.set('tamanho', '20');
  return apiRequest<ImportPreview>(`/api/v1/importacoes/${encodeURIComponent(batchId)}/preview?${params}`, { signal });
}
