import { projectRecurrenceOpportunities } from './projectRecurrenceOpportunities.js';
import { projectAiRecommendations } from './projectAiRecommendations.js';
import { projectProcessDiagnostic } from './projectProcessDiagnostic.js';

const ALLOWED_METRICS = new Set(Array.from({ length: 11 }, (_, index) => `MET-${String(index + 1).padStart(2, '0')}`));

export class MetricsApiConfigurationError extends Error {
  constructor(message) {
    super(message);
    this.name = 'MetricsApiConfigurationError';
    this.status = 503;
  }
}

export class MetricsApiResponseError extends Error {
  constructor(message, status = 502) {
    super(message);
    this.name = 'MetricsApiResponseError';
    this.status = status;
  }
}

function identityClaimFromBearer(authorization, claim) {
  try {
    const token = authorization.match(/^Bearer\s+(.+)$/i)?.[1];
    if (!token) throw new Error('Bearer ausente');
    const parts = token.split('.');
    if (parts.length !== 3) throw new Error('JWT inválido');
    const payload = JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'));
    const value = payload[claim];
    if (typeof value !== 'string' || !value.trim() || value.length > 64) {
      throw new Error('Identidade incompleta');
    }
    return value;
  } catch {
    const message = claim === 'company_id' ? 'A sessão não contém uma empresa válida.' : 'Autenticação obrigatória.';
    throw new MetricsApiResponseError(message, 401);
  }
}

export function companyIdFromBearer(authorization) {
  return identityClaimFromBearer(authorization, 'company_id');
}

function companyTarget(baseUrl, authorization, requestedCompanyId, path) {
  if (!baseUrl) throw new MetricsApiConfigurationError('Configure METRICS_API_BASE_URL para conectar à API.');
  let base;
  try {
    base = new URL(baseUrl);
    if (!['http:', 'https:'].includes(base.protocol) || base.username || base.password) throw new Error('URL inválida');
  } catch {
    throw new MetricsApiConfigurationError('A configuração da API de métricas é inválida.');
  }
  const companyId = requestedCompanyId ?? companyIdFromBearer(authorization);
  if (typeof companyId !== 'string' || !companyId.trim() || companyId.length > 64) {
    throw new MetricsApiResponseError('A empresa selecionada é inválida.', 400);
  }
  return new URL(`/api/v1/empresas/${encodeURIComponent(companyId)}${path}`, base);
}

function rankingTarget(baseUrl, authorization, requestedCompanyId, suffix) {
  return companyTarget(baseUrl, authorization, requestedCompanyId, `/ranking${suffix}`);
}

function catalogTarget(baseUrl, authorization, requestedCompanyId) {
  if (!baseUrl) throw new MetricsApiConfigurationError('Configure METRICS_API_BASE_URL para conectar à API.');
  let base;
  try {
    base = new URL(baseUrl);
    if (!['http:', 'https:'].includes(base.protocol) || base.username || base.password) throw new Error('URL inválida');
  } catch {
    throw new MetricsApiConfigurationError('A configuração da API de métricas é inválida.');
  }
  const companyId = requestedCompanyId ?? companyIdFromBearer(authorization);
  if (typeof companyId !== 'string' || !companyId.trim() || companyId.length > 64) {
    throw new MetricsApiResponseError('A empresa selecionada é inválida.', 400);
  }
  return new URL(`/api/v1/empresas/${encodeURIComponent(companyId)}/catalogo-modelos`, base);
}

function validateDashboardFilterOptions(body) {
  if (!Array.isArray(body) || body.length > 10000) {
    throw new MetricsApiResponseError('A API retornou um catálogo de ferramentas incompatível.');
  }
  const tools = new Map();
  for (const item of body) {
    if (!item || typeof item !== 'object' || Array.isArray(item)
      || typeof item.ferramentaId !== 'string' || !item.ferramentaId.trim() || item.ferramentaId.length > 64
      || typeof item.ferramenta !== 'string' || !item.ferramenta.trim()
      || typeof item.provedor !== 'string') {
      throw new MetricsApiResponseError('A API retornou um catálogo de ferramentas incompatível.');
    }
    const current = tools.get(item.ferramentaId);
    const candidate = { id: item.ferramentaId, name: item.ferramenta, provider: item.provedor };
    if (current && (current.name !== candidate.name || current.provider !== candidate.provider)) {
      throw new MetricsApiResponseError('A API retornou identificadores de ferramenta duplicados e inconsistentes.');
    }
    tools.set(candidate.id, candidate);
  }
  return { tools: [...tools.values()].sort((left, right) => left.name.localeCompare(right.name, 'pt-BR')) };
}

function validateMetric(metric) {
  if (!metric || typeof metric !== 'object' || Array.isArray(metric)
    || typeof metric.metricId !== 'string' || !ALLOWED_METRICS.has(metric.metricId)
    || !(metric.valor === null || (typeof metric.valor === 'number' && Number.isFinite(metric.valor)))
    || typeof metric.unidade !== 'string'
    || !['CONCLUSIVO', 'INCONCLUSIVO'].includes(metric.status)
    || (metric.status === 'CONCLUSIVO' && metric.valor === null)
    || (metric.status === 'INCONCLUSIVO' && metric.valor !== null)
    || !metric.cobertura || typeof metric.cobertura !== 'object' || Array.isArray(metric.cobertura)) {
    throw new MetricsApiResponseError('A API de métricas retornou um formato incompatível.');
  }
  const coverage = metric.cobertura;
  if (!Number.isInteger(coverage.total) || coverage.total < 0
    || !Number.isInteger(coverage.comDadosObrigatorios) || coverage.comDadosObrigatorios < 0
    || coverage.comDadosObrigatorios > coverage.total
    || !(coverage.percentual === null || (typeof coverage.percentual === 'number' && Number.isFinite(coverage.percentual)))
    || (coverage.percentual !== null && (coverage.percentual < 0 || coverage.percentual > 100))
    || typeof coverage.completa !== 'boolean'
    || !(coverage.observacao === null || typeof coverage.observacao === 'string')) {
    throw new MetricsApiResponseError('A API de métricas retornou uma cobertura inválida.');
  }

  // Explicit field allowlist: prompt, response, identifiers, and future upstream
  // fields can never leak through this adapter to the browser.
  return {
    metricId: metric.metricId,
    valor: metric.valor,
    unidade: metric.unidade,
    status: metric.status,
    cobertura: {
      total: coverage.total,
      comDadosObrigatorios: coverage.comDadosObrigatorios,
      percentual: coverage.percentual,
      completa: coverage.completa,
      observacao: coverage.observacao,
    },
  };
}

function validateResponse(body, requestedRange) {
  if (!body || typeof body !== 'object' || Array.isArray(body)
    || typeof body.formulaVersion !== 'string' || !body.formulaVersion.trim()
    || !body.periodo || typeof body.periodo !== 'object'
    || body.periodo.inicioInclusivo !== requestedRange.inicio
    || body.periodo.fimExclusivo !== requestedRange.fim
    || !Array.isArray(body.metricas)) {
    throw new MetricsApiResponseError('A API de métricas retornou um contrato incompatível com a consulta.');
  }

  const metrics = body.metricas.map(validateMetric);
  if (new Set(metrics.map((metric) => metric.metricId)).size !== metrics.length) {
    throw new MetricsApiResponseError('A API de métricas retornou indicadores duplicados.');
  }
  return {
    formulaVersion: body.formulaVersion,
    periodo: {
      inicioInclusivo: body.periodo.inicioInclusivo,
      fimExclusivo: body.periodo.fimExclusivo,
    },
    metricas: metrics,
  };
}

function validateWeights(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)
    || ![body.met03, body.met04, body.met09].every((value) => Number.isInteger(value) && value >= 1 && value <= 5)
    || typeof body.configurado !== 'boolean') {
    throw new MetricsApiResponseError('A API de ranking retornou pesos incompatíveis.');
  }
  return { met03: body.met03, met04: body.met04, met09: body.met09, configurado: body.configurado };
}

function validateRanking(body, requestedRange) {
  const metricIds = ['MET-03', 'MET-04', 'MET-09'];
  const directions = { 'MET-03': 'MENOR_MELHOR', 'MET-04': 'MAIOR_MELHOR', 'MET-09': 'MENOR_MELHOR' };
  if (!body || typeof body !== 'object' || Array.isArray(body)
    || typeof body.formulaVersion !== 'string'
    || !body.periodo || body.periodo.inicioInclusivo !== requestedRange.inicio
    || body.periodo.fimExclusivo !== requestedRange.fim
    || !Array.isArray(body.metricas) || !Array.isArray(body.colaboradores)
    || !Number.isInteger(body.quantidadePosicoes) || body.quantidadePosicoes < 0) {
    throw new MetricsApiResponseError('A API de ranking retornou uma resposta incompatível.');
  }
  const pesos = validateWeights(body.pesos);
  if (body.metricas.length !== 3 || body.metricas.some((metric) => !metric || typeof metric !== 'object'
    || !metricIds.includes(metric.metricId) || typeof metric.unidade !== 'string'
    || metric.direcao !== directions[metric.metricId])
    || new Set(body.metricas.map((metric) => metric.metricId)).size !== 3) {
    throw new MetricsApiResponseError('A API de ranking retornou métricas incompatíveis.');
  }
  const colaboradores = body.colaboradores.map((person) => {
    if (!person || typeof person !== 'object' || Array.isArray(person)
      || typeof person.funcionarioId !== 'string' || typeof person.dentroDoTop !== 'boolean'
      || !['ELEGIVEL', 'INELEGIVEL_DADOS_INSUFICIENTES'].includes(person.estadoDados)
      || !Array.isArray(person.metricasInconclusivas)
      || !(person.nome === null || typeof person.nome === 'string')
      || !(person.posicao === null || (Number.isInteger(person.posicao) && person.posicao > 0))
      || !(person.pontuacaoFinal === null || (typeof person.pontuacaoFinal === 'number' && Number.isFinite(person.pontuacaoFinal)))
      || person.metricasInconclusivas.some((metricId) => !metricIds.includes(metricId))) {
      throw new MetricsApiResponseError('A API de ranking retornou um colaborador incompatível.');
    }
    return {
      funcionarioId: person.funcionarioId, nome: person.nome, posicao: person.posicao,
      dentroDoTop: person.dentroDoTop, pontuacaoFinal: person.pontuacaoFinal,
      estadoDados: person.estadoDados, metricasInconclusivas: person.metricasInconclusivas,
    };
  });
  return {
    formulaVersion: body.formulaVersion,
    periodo: { inicioInclusivo: body.periodo.inicioInclusivo, fimExclusivo: body.periodo.fimExclusivo },
    pesos, metricas: body.metricas.map((metric) => ({
      metricId: metric.metricId, unidade: metric.unidade, direcao: metric.direcao,
    })),
    quantidadePosicoes: body.quantidadePosicoes, colaboradores,
  };
}

function selectProfileFields(value, fields) {
  return Object.fromEntries(fields.map((field) => {
    const item = value[field];
    if (!(item === null || typeof item === 'string' || Number.isFinite(item))) {
      throw new TypeError('Campo de perfil incompatível.');
    }
    return [field, item];
  }));
}

const SUPPRESSED_PROFILE_SAMPLE = 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION';
const PUBLISHED_PROFILE_SAMPLE = 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION';
const PROFILE_GROUP_FIELDS = ['profile_id', 'profile_name', 'eligible_count', 'profile_count', 'profile_share'];
const PROFILE_FEATURE_FIELDS = ['tokens_per_request_3m', 'distinct_tools_3m', 'success_rate_3m'];
const AXES_PROFILE_FEATURE_FIELDS = ['tokens_per_request_3m', 'active_days_3m'];
const ALL_PROFILE_FEATURE_FIELDS = ['tokens_per_request_3m', 'distinct_tools_3m', 'success_rate_3m', 'active_days_3m'];
const KMEANS_PROFILE_IDS = ['P01', 'P02'];
const AXES_PROFILE_IDS = ['BL', 'BR', 'EL', 'ER'];
const PROFILE_IDS = [...KMEANS_PROFILE_IDS, ...AXES_PROFILE_IDS];
// Os campos da geracao por eixos entram apenas quando o backend os envia, para
// que uma resposta da geracao anterior continue valida sem alteracao.
// Fronteiras: cortes da empresa no período, na escala de cada eixo. São números agregados,
// nunca de outra pessoa, e só existem para quem recebeu um perfil por eixos.
const PROFILE_BOUNDARY_FIELDS = ['tokens_per_request_3m_boundary', 'active_days_3m_boundary'];
const OPTIONAL_PROFILE_FIELDS = ['profile_instrument', 'active_days_3m', ...PROFILE_BOUNDARY_FIELDS];
const SYNTHETIC_PROFILE_SCOPE = 'SYNTHETIC_DEMONSTRATION_ONLY';

function projectProfileInference(inference) {
  if (inference === null) return null;
  const opcionais = OPTIONAL_PROFILE_FIELDS.filter((field) => field in inference);
  const result = selectProfileFields(inference, [
    'model_version', 'release_scope', 'profile_status', 'usage_evidence_band', 'profile_id', 'profile_name',
    ...PROFILE_FEATURE_FIELDS, ...opcionais,
  ]);
  if (result.release_scope !== SYNTHETIC_PROFILE_SCOPE || typeof result.model_version !== 'string') {
    throw new TypeError('Versão ou escopo de perfil incompatível.');
  }
  if (result.profile_status === 'ELIGIBLE') {
    const usadas = AXES_PROFILE_IDS.includes(result.profile_id)
      ? AXES_PROFILE_FEATURE_FIELDS : PROFILE_FEATURE_FIELDS;
    const naoUsadas = ALL_PROFILE_FEATURE_FIELDS.filter((field) => !usadas.includes(field));
    if (!PROFILE_IDS.includes(result.profile_id) || typeof result.profile_name !== 'string'
      || !usadas.every((field) => Number.isFinite(result[field]) && result[field] >= 0)
      || !naoUsadas.every((field) => result[field] === null || result[field] === undefined)
      || (usadas.includes('distinct_tools_3m') && !Number.isSafeInteger(result.distinct_tools_3m))
      || (usadas.includes('success_rate_3m') && result.success_rate_3m > 1)
      || !PROFILE_BOUNDARY_FIELDS.every((field) => result[field] === undefined || result[field] === null
        || (AXES_PROFILE_IDS.includes(result.profile_id) && Number.isFinite(result[field]) && result[field] >= 0))) {
      throw new TypeError('Características do perfil incompatíveis.');
    }
  } else if (!['NO_OBSERVED_USAGE', 'INSUFFICIENT_HISTORY', 'EMPLOYMENT_STATUS_UNDATED'].includes(result.profile_status)
    || !['profile_id', 'profile_name', ...PROFILE_FEATURE_FIELDS].every((field) => result[field] === null)
    || !PROFILE_BOUNDARY_FIELDS.every((field) => result[field] === undefined || result[field] === null)) {
    throw new TypeError('Perfil atribuído sem elegibilidade.');
  }
  return result;
}

function projectProfileDistribution(distribution) {
  if (distribution === null) return null;
  if (!Array.isArray(distribution)) throw new TypeError('Distribuição incompatível.');
  const groups = distribution.map((row) => selectProfileFields(row, ['sample_decision', ...PROFILE_GROUP_FIELDS]));
  if (groups.length === 1 && groups[0].sample_decision === SUPPRESSED_PROFILE_SAMPLE
    && PROFILE_GROUP_FIELDS.every((field) => groups[0][field] === null)) {
    return groups;
  }
  const total = groups[0]?.eligible_count;
  const ids = groups.map((group) => group.profile_id);
  const geracao = ids.length > 0 && ids.every((id) => AXES_PROFILE_IDS.includes(id)) ? AXES_PROFILE_IDS
    : ids.length > 0 && ids.every((id) => KMEANS_PROFILE_IDS.includes(id)) ? KMEANS_PROFILE_IDS : [];
  if (groups.length !== geracao.length || !Number.isSafeInteger(total) || total < 30
    || new Set(ids).size !== geracao.length
    || !groups.every((group) => group.sample_decision === PUBLISHED_PROFILE_SAMPLE
      && geracao.includes(group.profile_id) && typeof group.profile_name === 'string'
      && group.eligible_count === total && Number.isSafeInteger(group.profile_count) && group.profile_count >= 0
      && Number.isFinite(group.profile_share) && group.profile_share >= 0 && group.profile_share <= 1)
    || groups.reduce((sum, group) => sum + group.profile_count, 0) !== total) {
    throw new TypeError('Distribuição incompatível.');
  }
  return groups;
}

function projectProfileMajority(majority) {
  if (majority === null || majority === undefined) return null;
  const result = selectProfileFields(majority, [
    'status', 'profile_id', 'profile_name', 'profile_share', 'profile_count', 'eligible_count', 'rule_id', 'action', 'rationale',
  ]);
  if (result.status === 'DISPONIVEL') {
    // O perfil predominante entre N perfis precisa passar de 1/N: com dois isso
    // e mais de metade, com quatro e mais de um quarto. Abaixo disso seria empate.
    const minimo = 1 / (AXES_PROFILE_IDS.includes(result.profile_id)
      ? AXES_PROFILE_IDS.length : KMEANS_PROFILE_IDS.length);
    if (!PROFILE_IDS.includes(result.profile_id) || typeof result.profile_name !== 'string'
      || !Number.isFinite(result.profile_share) || result.profile_share <= minimo || result.profile_share > 1
      || !Number.isSafeInteger(result.profile_count) || !Number.isSafeInteger(result.eligible_count)
      || result.profile_count < 1 || result.eligible_count < result.profile_count
      || result.rule_id !== 'REVISAR_USO_EQUIPE'
      || typeof result.action !== 'string' || !result.action
      || typeof result.rationale !== 'string' || !result.rationale) {
      throw new TypeError('Perfil predominante incompatível.');
    }
  } else if (!['EMPATE', 'SEM_PERFIS_ELEGIVEIS'].includes(result.status)
    || !['profile_id', 'profile_name', 'profile_share', 'profile_count', 'eligible_count', 'rule_id', 'action', 'rationale']
      .every((field) => result[field] === null)) {
    throw new TypeError('Perfil predominante incompatível.');
  }
  return result;
}

function projectAiProfiles(body, employeeId, companyId, period) {
  if (body.company_id !== companyId || body.period !== period) {
    throw new TypeError('Escopo de perfil incompatível.');
  }
  const scope = selectProfileFields(body, ['company_id', 'period']);
  if (employeeId !== null) {
    if (body.employee_id !== employeeId) throw new TypeError('Identidade do perfil incompatível.');
    return {
      ...scope,
      employee_id: employeeId,
      resultado: projectProfileInference(body.resultado),
    };
  }
  if (body.release_scope !== SYNTHETIC_PROFILE_SCOPE
    || (body.distribution === null ? body.model_version !== null : typeof body.model_version !== 'string')) {
    throw new TypeError('Versão ou escopo de perfil incompatível.');
  }
  return {
    ...scope,
    ...(typeof body.department_id === 'string' ? { department_id: body.department_id } : {}),
    ...selectProfileFields(body, ['model_version', 'release_scope']),
    distribution: projectProfileDistribution(body.distribution),
    ...(typeof body.department_id === 'string' ? { majority: projectProfileMajority(body.majority) } : {}),
  };
}

export function createMetricsApiClient({ baseUrl, fetchImplementation = fetch, timeoutMs = 5000 }) {
  async function getScopedDashboardSnapshot({ authorization, companyId, period, own, preserveNotFound, preserveUnavailable }, path, project) {
      const expectedCompany = companyId ?? companyIdFromBearer(authorization);
      // Confere a resposta em relação à sessão. A autenticação do JWT continua no backend.
      const expectedEmployee = own ? identityClaimFromBearer(authorization, 'sub') : null;
      const target = companyTarget(baseUrl, authorization, expectedCompany, path);
      if (period !== undefined) target.searchParams.set('period', period);
      let response;
      try {
        response = await fetchImplementation(target, {
          headers: { Accept: 'application/json', Authorization: authorization },
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new MetricsApiResponseError('A API de métricas está indisponível.', 503);
      }
      if ([400, 401, 403].includes(response.status)) {
        throw new MetricsApiResponseError('A API de métricas recusou a consulta.', response.status);
      }
      if (preserveUnavailable && response.status === 503) {
        throw new MetricsApiResponseError('A API de métricas está indisponível.', 503);
      }
      if (preserveNotFound && response.status === 404) {
        throw new MetricsApiResponseError('Recurso não encontrado.', 404);
      }
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível carregar o dashboard.');
      try {
        return project(await response.json(), expectedEmployee, expectedCompany, period);
      } catch {
        throw new MetricsApiResponseError('A API de métricas retornou um formato incompatível.');
      }
  }

  return {
    getAiProfiles(consulta) {
      return getScopedDashboardSnapshot(consulta, consulta.own ? '/perfis-ia/me' : '/perfis-ia/distribuicao', projectAiProfiles);
    },
    getAiRecommendations(consulta) {
      return getScopedDashboardSnapshot(consulta, consulta.own ? '/recomendacoes-ia/me' : '/recomendacoes-ia/agregadas',
        (body, employeeId, companyId, period) => projectAiRecommendations(body, {
          companyId, period, employeeId, manager: consulta.manager,
        }));
    },
    getProcessDiagnostic(consulta) {
      const processId = 'PROC-001';
      return getScopedDashboardSnapshot({ ...consulta, preserveNotFound: true }, `/processos/${processId}/diagnostico`,
        (body, _employee, company) => projectProcessDiagnostic(body, company, processId));
    },
    getRecurrenceOpportunities(consulta) {
      const contextId = consulta.contextId;
      const path = contextId === undefined
        ? '/oportunidades-recorrencia'
        : `/oportunidades-recorrencia/${encodeURIComponent(contextId)}`;
      return getScopedDashboardSnapshot({ ...consulta, preserveNotFound: contextId !== undefined, preserveUnavailable: true },
        path, (body, _employee, company, period) => projectRecurrenceOpportunities(body, company, period, contextId));
    },
    async getDashboardFilterOptions({ authorization, companyId: requestedCompanyId }) {
      const target = catalogTarget(baseUrl, authorization, requestedCompanyId);
      let response;
      try {
        response = await fetchImplementation(target, {
          method: 'GET',
          headers: { Accept: 'application/json', Authorization: authorization },
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new MetricsApiResponseError('A API do catálogo de ferramentas está indisponível.', 503);
      }
      if (response.status === 401 || response.status === 403) {
        throw new MetricsApiResponseError('A API recusou a consulta dos filtros autorizados.', response.status);
      }
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível consultar os filtros autorizados.', 502);
      let body;
      try { body = await response.json(); }
      catch { throw new MetricsApiResponseError('A API retornou um catálogo de ferramentas inválido.'); }
      return validateDashboardFilterOptions(body);
    },
    async getMetrics({ authorization, range, filters = {}, companyId: requestedCompanyId }) {
      if (!baseUrl) throw new MetricsApiConfigurationError('Configure METRICS_API_BASE_URL para conectar à API.');

      let base;
      try {
        base = new URL(baseUrl);
        if (!['http:', 'https:'].includes(base.protocol) || base.username || base.password) throw new Error('URL inválida');
      } catch {
        throw new MetricsApiConfigurationError('A configuração da API de métricas é inválida.');
      }

      const companyId = requestedCompanyId ?? companyIdFromBearer(authorization);
      if (typeof companyId !== 'string' || !companyId.trim() || companyId.length > 64) {
        throw new MetricsApiResponseError('A empresa selecionada é inválida.', 400);
      }
      const target = new URL(`/api/v1/empresas/${encodeURIComponent(companyId)}/metricas`, base);
      target.searchParams.set('inicio', range.inicio);
      target.searchParams.set('fim', range.fim);
      if (filters.departmentId) target.searchParams.set('departamentoId', filters.departmentId);
      if (filters.toolId) target.searchParams.set('ferramentaId', filters.toolId);

      let response;
      try {
        response = await fetchImplementation(target, {
          method: 'GET',
          headers: { Accept: 'application/json', Authorization: authorization },
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new MetricsApiResponseError('A API de métricas está indisponível.', 503);
      }

      if (response.status === 401 || response.status === 403) {
        throw new MetricsApiResponseError('A API de métricas recusou a consulta.', response.status);
      }
      if (response.status === 400 || response.status === 422) {
        throw new MetricsApiResponseError('A API recusou os filtros enviados.', 400);
      }
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível consultar as métricas.', 502);

      let body;
      try {
        body = await response.json();
      } catch {
        throw new MetricsApiResponseError('A API de métricas retornou uma resposta inválida.');
      }
      return validateResponse(body, range);
    },
    async getRanking({ authorization, range, departmentId, companyId: requestedCompanyId }) {
      const target = rankingTarget(baseUrl, authorization, requestedCompanyId, '');
      target.searchParams.set('inicio', range.inicio);
      target.searchParams.set('fim', range.fim);
      if (departmentId) target.searchParams.set('departamentoId', departmentId);
      let response;
      try {
        response = await fetchImplementation(target, {
          method: 'GET', headers: { Accept: 'application/json', Authorization: authorization },
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new MetricsApiResponseError('A API de ranking está indisponível.', 503);
      }
      if (response.status === 401 || response.status === 403) throw new MetricsApiResponseError('A API recusou a consulta de ranking.', response.status);
      if (response.status === 400 || response.status === 422) throw new MetricsApiResponseError('A API recusou o período ou departamento enviado.', 400);
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível consultar o ranking.', 502);
      let body;
      try { body = await response.json(); } catch { throw new MetricsApiResponseError('A API de ranking retornou uma resposta inválida.'); }
      return validateRanking(body, range);
    },
    async getRankingWeights({ authorization, companyId: requestedCompanyId }) {
      return requestRankingWeights('GET', undefined, authorization, requestedCompanyId);
    },
    async saveRankingWeights({ authorization, companyId: requestedCompanyId, weights }) {
      return requestRankingWeights('PUT', weights, authorization, requestedCompanyId);
    },
    async getRecurrenceSettings({ authorization, companyId: requestedCompanyId }) {
      return requestRecurrenceSettings('GET', undefined, authorization, requestedCompanyId);
    },
    async saveRecurrenceSettings({ authorization, companyId: requestedCompanyId, settings }) {
      return requestRecurrenceSettings('PUT', settings, authorization, requestedCompanyId);
    },
    async simulateRecurrence({ authorization, period, minimoChamadas, custoCriacaoSolucaoUsd, reducaoEsperadaPercentual }) {
      const target = companyTarget(baseUrl, authorization, undefined, '/oportunidades-recorrencia/simulacao');
      target.searchParams.set('period', period);
      let response;
      try {
        response = await fetchImplementation(target, {
          method: 'POST', headers: { Accept: 'application/json', Authorization: authorization,
            'Content-Type': 'application/json' }, body: JSON.stringify({ minimoChamadas,
            custoCriacaoSolucaoUsd, reducaoEsperadaPercentual }),
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch { throw new MetricsApiResponseError('A API de oportunidades está indisponível.', 503); }
      if (response.status === 401 || response.status === 403) throw new MetricsApiResponseError('A API recusou a simulação.', response.status);
      if (response.status === 400 || response.status === 422) throw new MetricsApiResponseError('A API recusou os dados da simulação.', 400);
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível simular o limiar.', 502);
      let body;
      try { body = await response.json(); } catch { throw new MetricsApiResponseError('A API retornou uma simulação inválida.'); }
      if (!Number.isInteger(body?.minimoChamadas) || !Number.isInteger(body?.contextosAtivados)
        || !Number.isInteger(body?.chamadasNosContextos) || typeof body?.estadoEconomico !== 'string') {
        throw new MetricsApiResponseError('A API retornou uma simulação incompatível.');
      }
      return body;
    },
  };

  async function requestRankingWeights(method, weights, authorization, requestedCompanyId) {
    const target = rankingTarget(baseUrl, authorization, requestedCompanyId, '/pesos');
    let response;
    try {
      response = await fetchImplementation(target, {
        method, headers: { Accept: 'application/json', Authorization: authorization, ...(weights ? { 'Content-Type': 'application/json' } : {}) },
        ...(weights ? { body: JSON.stringify(weights) } : {}), signal: AbortSignal.timeout(timeoutMs),
      });
    } catch {
      throw new MetricsApiResponseError('A API de ranking está indisponível.', 503);
    }
    if (response.status === 401 || response.status === 403) throw new MetricsApiResponseError('A API recusou a operação de pesos.', response.status);
    if (response.status === 400 || response.status === 422) throw new MetricsApiResponseError('A API recusou os pesos informados.', 400);
    if (!response.ok) throw new MetricsApiResponseError('Não foi possível consultar ou salvar os pesos.', 502);
    let body;
    try { body = await response.json(); } catch { throw new MetricsApiResponseError('A API de ranking retornou uma resposta inválida.'); }
    return validateWeights(body);
  }

  async function requestRecurrenceSettings(method, settings, authorization, requestedCompanyId) {
    const target = companyTarget(baseUrl, authorization, requestedCompanyId, '/ranking/recurrence-settings');
    let response;
    try {
      response = await fetchImplementation(target, {
        method, headers: { Accept: 'application/json', Authorization: authorization, ...(settings ? { 'Content-Type': 'application/json' } : {}) },
        ...(settings ? { body: JSON.stringify(settings) } : {}), signal: AbortSignal.timeout(timeoutMs),
      });
    } catch { throw new MetricsApiResponseError('A API do agente está indisponível.', 503); }
    if (response.status === 401 || response.status === 403) throw new MetricsApiResponseError('A API recusou a operação do agente.', response.status);
    if (response.status === 400 || response.status === 422) throw new MetricsApiResponseError('A API recusou os parâmetros do agente.', 400);
    if (!response.ok) throw new MetricsApiResponseError('Não foi possível consultar ou salvar a configuração do agente.', 502);
    let body;
    try { body = await response.json(); } catch { throw new MetricsApiResponseError('A API do agente retornou uma resposta inválida.'); }
    if (!Number.isInteger(body?.minimoChamadas) || typeof body?.configurado !== 'boolean'
      || !(body.custoCriacaoSolucaoUsd === null || Number.isFinite(body.custoCriacaoSolucaoUsd))
      || !(body.reducaoEsperadaPercentual === null || Number.isFinite(body.reducaoEsperadaPercentual))) {
      throw new MetricsApiResponseError('A API do agente retornou uma configuração incompatível.');
    }
    return body;
  }
}
