const countFields = ['casos', 'casosComSequenciaValida', 'casosComDuracaoValida', 'eventosIncompletos'];
const patternFields = ['casosComRepeticao', 'casosComRotaExcepcional', 'casosComDuplaConferencia'];
const proposals = new Set(['REPETICAO_PREDOMINANTE', 'REPETICAO_PARCIAL_COM_EXCECOES', 'REPETICAO_PARCIAL',
  'ROTA_EXCEPCIONAL_OBSERVADA']);
const abstentions = new Set(['AMOSTRA_INSUFICIENTE', 'DADOS_INCOMPLETOS']);
const observations = new Set(['DUPLA_CONFERENCIA_OBSERVADA', 'SEM_PADRAO_OBSERVADO']);

function requireValid(condition) {
  if (!condition) throw new TypeError('Resposta de diagnóstico incompatível.');
}

function count(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function projectEvidence(body, minimum, abstained) {
  requireValid(body && countFields.every(field => count(body[field])) && Array.isArray(body.variantes));
  const denominator = body.casosComSequenciaValida;
  requireValid(denominator <= body.casos && body.casosComDuracaoValida <= body.casos
    && abstained === (denominator < minimum));
  requireValid(patternFields.every(field => abstained ? body[field] === null
    : count(body[field]) && body[field] <= denominator));
  const variantes = body.variantes.map(({ casos, etapas }) => {
    requireValid(count(casos) && casos > 0 && Array.isArray(etapas) && etapas.length > 0);
    return { casos, etapas: etapas.map(({ atividade, papel }) => {
      requireValid(typeof atividade === 'string' && typeof papel === 'string');
      return { atividade, papel };
    }) };
  });
  requireValid(variantes.reduce((sum, item) => sum + item.casos, 0) === (abstained ? 0 : denominator));
  requireValid(body.atividadeRecorrente === null || (!abstained && typeof body.atividadeRecorrente === 'string'));
  return { ...Object.fromEntries([...countFields, ...patternFields].map(field => [field, body[field]])),
    atividadeRecorrente: body.atividadeRecorrente, variantes };
}

export function projectProcessDiagnostic(body, empresaId, processoId) {
  requireValid(body?.empresaId === empresaId && body.processoId === processoId);
  const { estado, processo, fonte, evidencias, proposta } = body;
  const scope = { empresaId, processoId, estado };
  if (estado === 'INDISPONIVEL') {
    requireValid([processo, fonte, evidencias, proposta].every(value => value === null));
    return { ...scope, processo, fonte, evidencias, proposta };
  }
  const abstained = abstentions.has(estado);
  const canPropose = proposals.has(estado);
  requireValid((abstained || canPropose || observations.has(estado)) && typeof processo === 'string');
  requireValid(fonte?.tipo === 'SYNTHETIC_DEMONSTRATION' && typeof fonte.versao === 'string'
    && /^[a-f0-9]{64}$/.test(fonte.sha256Eventos) && typeof fonte.versaoRegras === 'string'
    && Number.isSafeInteger(fonte.minimoCasos) && fonte.minimoCasos > 0);
  const fields = ['acao', 'hipotese', 'experimento', 'metrica', 'restricao'];
  requireValid(canPropose ? proposta && fields.every(field => typeof proposta[field] === 'string') : proposta === null);
  const { tipo, versao, sha256Eventos, versaoRegras, minimoCasos } = fonte;
  return { ...scope, processo, fonte: { tipo, versao, sha256Eventos, versaoRegras, minimoCasos },
    evidencias: projectEvidence(evidencias, minimoCasos, abstained),
    proposta: proposta && Object.fromEntries(fields.map(field => [field, proposta[field]])) };
}
