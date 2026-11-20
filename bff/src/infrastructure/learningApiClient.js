import { companyIdFromBearer } from './metricsApiClient.js';

const VALID_TRACE_ID = /^[A-Za-z0-9._-]{1,100}$/;

const ERRORS = new Map([
  [400, ['INVALID_REQUEST', 'Não foi possível validar os dados da operação.']],
  [401, ['UNAUTHORIZED', 'Autenticação obrigatória.']],
  [403, ['FORBIDDEN', 'Você não tem permissão para esta operação.']],
  [404, ['NOT_FOUND', 'Recurso não encontrado.']],
  [405, ['METHOD_NOT_ALLOWED', 'Método não permitido.']],
  [409, ['CONFLICT', 'A operação não é permitida no estado atual.']],
  [413, ['PAYLOAD_TOO_LARGE', 'O corpo da requisição excede o limite permitido.']],
  [422, ['INVALID_REQUEST', 'Não foi possível validar os dados da operação.']],
  [503, ['UPSTREAM_UNAVAILABLE', 'A API está indisponível.']],
  [502, ['DASHBOARD_ERROR', 'Não foi possível concluir a operação de aprendizado.']],
]);

export function learningFailure(status, safeMessage) {
  const errorStatus = ERRORS.has(status) ? status : 502;
  const [code, message] = ERRORS.get(errorStatus);
  return { status: errorStatus, body: { code, message: safeMessage ?? message } };
}

export function createLearningApiClient({ baseUrl, fetchImplementation = fetch, timeoutMs = 5000 }) {
  return async function requestLearning({ path, method, searchParams, authorization, body, idempotencyKey }) {
    let companyId;
    try {
      companyId = companyIdFromBearer(authorization);
    } catch {
      return learningFailure(401);
    }
    if (companyId === '.' || companyId === '..' || /[\\/]/.test(companyId)) return learningFailure(401);

    let base;
    try {
      base = new URL(baseUrl);
    } catch {
      return learningFailure(503);
    }
    if (!['http:', 'https:'].includes(base.protocol) || base.username || base.password) {
      return learningFailure(503);
    }
    const target = new URL('/api/v1/empresas/' + encodeURIComponent(companyId) + '/aprendizado' + path, base);
    target.search = searchParams.toString();

    const headers = { Accept: 'application/json', Authorization: authorization };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (idempotencyKey !== undefined) headers['Idempotency-Key'] = idempotencyKey;

    let upstream;
    try {
      upstream = await fetchImplementation(target, {
        method,
        headers,
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
        signal: AbortSignal.timeout(timeoutMs),
        redirect: 'error',
      });
    } catch {
      return learningFailure(503);
    }

    if (upstream.status === 204) return { status: 204, body: null };
    if (!upstream.ok) {
      const failure = learningFailure(upstream.status);
      const traceId = upstream.headers.get('X-Trace-Id');
      if (traceId !== null && VALID_TRACE_ID.test(traceId)) failure.body.traceId = traceId;
      return failure;
    }
    try {
      return { status: upstream.status, body: await upstream.json() };
    } catch {
      return learningFailure(502);
    }
  };
}
