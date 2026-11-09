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

function companyIdFromBearer(authorization) {
  try {
    const token = authorization.match(/^Bearer\s+(.+)$/i)?.[1];
    if (!token) throw new Error('Bearer ausente');
    const parts = token.split('.');
    if (parts.length !== 3) throw new Error('JWT inválido');
    const payload = JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'));
    const companyId = payload.company_id;
    if (typeof companyId !== 'string' || !companyId.trim() || companyId.length > 64) {
      throw new Error('Empresa ausente');
    }
    return companyId;
  } catch {
    throw new MetricsApiResponseError('A sessão não contém uma empresa válida.', 401);
  }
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

function projectAiProfiles(body, own, companyId, period) {
  if (body.company_id !== companyId || body.period !== period) {
    throw new TypeError('Escopo de perfil incompatível.');
  }
  const scope = selectProfileFields(body, ['company_id', 'period']);
  if (own) {
    return {
      ...scope,
      ...selectProfileFields(body, ['employee_id']),
      resultado: body.resultado === null ? null : selectProfileFields(body.resultado, [
        'model_version', 'release_scope', 'profile_status', 'usage_evidence_band', 'profile_id', 'profile_name',
        'tokens_per_request_3m', 'distinct_tools_3m', 'success_rate_3m',
      ]),
    };
  }
  return {
    ...scope,
    ...(typeof body.department_id === 'string' ? { department_id: body.department_id } : {}),
    ...selectProfileFields(body, ['model_version', 'release_scope']),
    distribution: body.distribution === null ? null : body.distribution.map((row) => selectProfileFields(row, [
      'sample_decision', 'profile_id', 'profile_name', 'eligible_count', 'profile_count', 'profile_share',
    ])),
  };
}

export function createMetricsApiClient({ baseUrl, fetchImplementation = fetch, timeoutMs = 5000 }) {
  return {
    async getAiProfiles({ authorization, companyId, period, own }) {
      const expectedCompany = companyId ?? companyIdFromBearer(authorization);
      const target = companyTarget(baseUrl, authorization, expectedCompany,
        own ? '/perfis-ia/me' : '/perfis-ia/distribuicao');
      target.searchParams.set('period', period);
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
      if (!response.ok) throw new MetricsApiResponseError('Não foi possível carregar o dashboard.');
      try {
        return projectAiProfiles(await response.json(), own, expectedCompany, period);
      } catch {
        throw new MetricsApiResponseError('A API de métricas retornou um formato incompatível.');
      }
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
}
