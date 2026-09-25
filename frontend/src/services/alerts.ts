import { isLosslessNumber, parse } from 'lossless-json';
import { apiRequest, ApiError } from './api';

export type AlertCategory = 'ORCAMENTO' | 'LICENCA' | 'FATURA_AUSENTE';
export type AlertSeverity = 'AVISO' | 'CRITICO';
export type AlertStatus = 'ATIVO' | 'RESOLVIDO';

export interface AlertEvidence {
  chave: string;
  rotulo: string;
  valor: string;
  unidade: string | null;
}

export interface FinOpsAlert {
  id: string;
  periodo: string;
  categoria: AlertCategory;
  severidade: AlertSeverity;
  status: AlertStatus;
  titulo: string;
  causa: string;
  evidencias: AlertEvidence[];
  acaoRecomendada: string | null;
  referenciaOrigem: string;
  criadoEm: string;
  atualizadoEm: string;
  resolvidoEm: string | null;
}

export interface AlertPage {
  itens: FinOpsAlert[];
  pagina: number;
  tamanho: number;
  totalElementos: bigint;
  totalPaginas: number;
  totaisPorStatus: {
    ativos: bigint;
    resolvidos: bigint;
  };
}

export interface AlertFilters {
  status?: AlertStatus;
  categorias?: AlertCategory[];
  severidades?: AlertSeverity[];
  periodoInicio?: string;
  periodoFim?: string;
  pagina?: number;
  tamanho?: number;
}

const categories = new Set<AlertCategory>(['ORCAMENTO', 'LICENCA', 'FATURA_AUSENTE']);
const severities = new Set<AlertSeverity>(['AVISO', 'CRITICO']);
const statuses = new Set<AlertStatus>(['ATIVO', 'RESOLVIDO']);
const longFields = new Set(['totalElementos', 'ativos', 'resolvidos']);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function isString(value: unknown, maximum: number): value is string {
  return typeof value === 'string' && value.length > 0 && value.length <= maximum;
}

function isNullableString(value: unknown, maximum: number): value is string | null {
  return value === null || isString(value, maximum);
}

function isInstant(value: unknown): value is string {
  return typeof value === 'string' && Number.isFinite(Date.parse(value));
}

function isNonNegativeInteger(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0;
}

function isNonNegativeLong(value: unknown): value is bigint {
  return typeof value === 'bigint' && value >= 0n && value <= 9_223_372_036_854_775_807n;
}

function isEvidence(value: unknown): value is AlertEvidence {
  return isRecord(value)
    && isString(value.chave, 80)
    && /^[a-z][A-Za-z0-9]*$/.test(value.chave)
    && isString(value.rotulo, 120)
    && isString(value.valor, 500)
    && isNullableString(value.unidade, 30);
}

function isAlert(value: unknown): value is FinOpsAlert {
  if (!isRecord(value)) return false;
  if (!isString(value.status, 20) || !statuses.has(value.status as AlertStatus)) return false;

  const resolvedAtIsConsistent = value.status === 'ATIVO'
    ? value.resolvidoEm === null
    : isInstant(value.resolvidoEm);

  return isString(value.id, 64)
    && isString(value.periodo, 7)
    && /^\d{4}-(0[1-9]|1[0-2])$/.test(value.periodo)
    && isString(value.categoria, 30)
    && categories.has(value.categoria as AlertCategory)
    && isString(value.severidade, 20)
    && severities.has(value.severidade as AlertSeverity)
    && isString(value.titulo, 150)
    && isString(value.causa, 500)
    && Array.isArray(value.evidencias)
    && value.evidencias.length >= 1
    && value.evidencias.length <= 20
    && value.evidencias.every(isEvidence)
    && isNullableString(value.acaoRecomendada, 1000)
    && isString(value.referenciaOrigem, 150)
    && isInstant(value.criadoEm)
    && isInstant(value.atualizadoEm)
    && resolvedAtIsConsistent;
}

function isAlertPage(value: unknown): value is AlertPage {
  if (!isRecord(value) || !Array.isArray(value.itens) || !isRecord(value.totaisPorStatus)) return false;

  return isNonNegativeInteger(value.pagina)
    && isNonNegativeInteger(value.tamanho)
    && value.tamanho >= 1
    && value.tamanho <= 100
    && value.itens.length <= value.tamanho
    && value.itens.every(isAlert)
    && isNonNegativeLong(value.totalElementos)
    && isNonNegativeInteger(value.totalPaginas)
    && isNonNegativeLong(value.totaisPorStatus.ativos)
    && isNonNegativeLong(value.totaisPorStatus.resolvidos);
}

async function parseAlertResponse(response: Response) {
  return parse(await response.text(), (key, value) => {
    if (!isLosslessNumber(value)) return value;
    const text = value.toString();
    return longFields.has(key) && /^\d+$/.test(text) ? BigInt(text) : Number(text);
  });
}

function incompatible(payload: unknown): never {
  throw new ApiError('A API retornou dados de alertas em formato incompatível.', 0, payload);
}

export async function listAlerts(filters: AlertFilters = {}, signal?: AbortSignal) {
  const params = new URLSearchParams({
    pagina: String(filters.pagina ?? 0),
    tamanho: String(filters.tamanho ?? 20),
  });
  if (filters.status) params.set('status', filters.status);
  if (filters.categorias?.length) params.set('categorias', filters.categorias.join(','));
  if (filters.severidades?.length) params.set('severidades', filters.severidades.join(','));
  if (filters.periodoInicio) params.set('periodoInicio', filters.periodoInicio);
  if (filters.periodoFim) params.set('periodoFim', filters.periodoFim);

  const payload = await apiRequest<unknown>(`/api/v1/finops/alertas?${params}`, {
    method: 'GET', signal, parseResponse: parseAlertResponse,
  });
  return isAlertPage(payload) ? payload : incompatible(payload);
}

export async function getAlert(alertId: string, signal?: AbortSignal) {
  const payload = await apiRequest<unknown>(
    `/api/v1/finops/alertas/${encodeURIComponent(alertId)}`,
    { method: 'GET', signal, parseResponse: parseAlertResponse },
  );
  return isAlert(payload) ? payload : incompatible(payload);
}

export async function resolveAlert(alertId: string) {
  const payload = await apiRequest<unknown>(
    `/api/v1/finops/alertas/${encodeURIComponent(alertId)}/resolucao`,
    { method: 'PATCH', parseResponse: parseAlertResponse },
  );
  return isAlert(payload) ? payload : incompatible(payload);
}
