const ML_EVIDENCE = new Set(['usage_evidence_band', 'tokens_per_request_3m', 'distinct_tools_3m', 'success_rate_3m']);
const AGGREGATE_EVIDENCE = new Set(['eligible_count', 'profile_share_P01', 'profile_share_P02']);
const ML_STATES = ['DISPONIVEL', 'SEM_ACAO_ELEGIVEL', 'INDISPONIVEL'];

function requireValid(ok) {
  if (!ok) throw new TypeError('Resposta de recomendações incompatível.');
}

function projectCoverage(coverage) {
  requireValid(Number.isSafeInteger(coverage?.total) && coverage.total > 0
    && coverage.comDadosObrigatorios === coverage.total && coverage.completa === true
    && coverage.percentual === 100 && typeof coverage.observacao === 'string');
  const { total, comDadosObrigatorios, percentual, completa, observacao } = coverage;
  return { total, comDadosObrigatorios, percentual, completa, observacao };
}

function projectEvidence(evidence, ml, personal) {
  const { chave, fonte, valor, unidade, versao, cobertura } = evidence;
  requireValid(typeof versao === 'string' && (typeof unidade === 'string' || unidade === null));
  if (ml) {
    requireValid(fonte === 'SUI-377' && (personal ? ML_EVIDENCE : AGGREGATE_EVIDENCE).has(chave)
      && (chave === 'usage_evidence_band' ? valor === 'FIVE_OR_MORE_REQUESTS' : Number.isFinite(valor))
      && cobertura === null);
    if (chave === 'eligible_count') {
      requireValid(Number.isSafeInteger(valor) && valor >= 30 && unidade === 'COLABORADORES');
    }
    return { chave, fonte, valor, unidade, versao, cobertura: null };
  }
  requireValid(chave === 'MET-08' && fonte === 'ai_billing' && unidade === 'PERCENTUAL_CUSTO_SEM_MODELO'
    && Number.isFinite(valor) && valor > 0 && valor <= 100);
  return { chave, fonte, valor, unidade, versao, cobertura: projectCoverage(cobertura) };
}

function projectAction(item, personal, manager, ordem) {
  const { origem, regra_id, regra_versao, prioridade, profile_id, model_version, acao, justificativa, limitacao } = item;
  requireValid([regra_id, regra_versao, acao, justificativa, limitacao].every((value) => typeof value === 'string')
    && prioridade === ordem && Array.isArray(item.evidencias) && item.evidencias.length > 0);
  const ml = origem === 'ML';
  if (ml) {
    requireValid(typeof model_version === 'string'
      && (personal ? ['P01', 'P02'].includes(profile_id) : profile_id === null));
  } else {
    requireValid(origem === 'DETERMINISTICA' && !personal && !manager && profile_id === null && model_version === null);
  }
  return { origem, regra_id, regra_versao, prioridade, profile_id, model_version, acao, justificativa,
    evidencias: item.evidencias.map((evidence) => projectEvidence(evidence, ml, personal)), limitacao };
}

export function projectAiRecommendations(body, { companyId, period, employeeId, manager }) {
  const personal = employeeId !== null;
  requireValid(body.company_id === companyId && body.period === period && ML_STATES.includes(body.estado_ml)
    && Array.isArray(body.acoes));
  requireValid(personal ? body.employee_id === employeeId && body.department_id === undefined : body.employee_id === undefined);
  requireValid(manager ? typeof body.department_id === 'string' && body.department_id.length > 0
    : body.department_id === undefined);
  requireValid(body.estado_finops === undefined
    || (!personal && !manager && ['CONCLUSIVO', 'INCONCLUSIVO'].includes(body.estado_finops)));
  const acoes = body.acoes.map((item, i) => projectAction(item, personal, manager, i + 1));
  requireValid((body.estado_ml === 'DISPONIVEL') === acoes.some((item) => item.origem === 'ML'));
  return { company_id: companyId, period, estado_ml: body.estado_ml, acoes,
    ...(body.estado_finops === undefined ? {} : { estado_finops: body.estado_finops }),
    ...(personal ? { employee_id: employeeId } : {}),
    ...(manager ? { department_id: body.department_id } : {}) };
}
