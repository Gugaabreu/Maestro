const STATES = new Set(['OPORTUNIDADE_DISPONIVEL', 'NENHUMA_OPORTUNIDADE', 'DADOS_INSUFICIENTES']);
const CONTEXT_ID = /^[a-f0-9]{64}$/;

function requireValid(condition) {
  if (!condition) throw new TypeError('Resposta de oportunidades de recorrência incompatível.');
}

function count(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function evidence(value) {
  requireValid(count(value?.registrosConsolidados) && typeof value.ferramentaPredominante === 'string'
    && typeof value.modeloPredominante === 'string' && typeof value.departamentos === 'string'
    && ['DISPONIVEL', 'GRUPO_PEQUENO_SUPRIMIDO'].includes(value.pessoas?.estado)
    && (value.pessoas.quantidade === null || count(value.pessoas.quantidade))
    && (value.pessoas.estado === 'DISPONIVEL') === Number.isSafeInteger(value.pessoas.quantidade)
    && typeof value.tokensEntradaMediosPorChamada === 'number' && value.tokensEntradaMediosPorChamada >= 0
    && typeof value.tokensSaidaMediosPorChamada === 'number' && value.tokensSaidaMediosPorChamada >= 0);
  return { registrosConsolidados: value.registrosConsolidados, ferramentaPredominante: value.ferramentaPredominante,
    modeloPredominante: value.modeloPredominante, departamentos: value.departamentos,
    pessoas: { quantidade: value.pessoas.quantidade, estado: value.pessoas.estado },
    tokensEntradaMediosPorChamada: value.tokensEntradaMediosPorChamada,
    tokensSaidaMediosPorChamada: value.tokensSaidaMediosPorChamada };
}

function cost(value) {
  requireValid(['DISPONIVEL', 'PRECOS_OU_TOKENS_INCOMPLETOS'].includes(value?.estadoEconomico)
    && (value.valorUsd === null || (typeof value.valorUsd === 'number' && value.valorUsd >= 0))
    && (value.estadoEconomico === 'DISPONIVEL') === (typeof value.valorUsd === 'number'));
  return { valorUsd: value.valorUsd, estadoEconomico: value.estadoEconomico };
}

function summary({ contextoId, titulo, chamadas, evidencias, custoEstimado }) {
  requireValid(typeof contextoId === 'string' && CONTEXT_ID.test(contextoId)
    && typeof titulo === 'string' && titulo.length > 0 && count(chamadas));
  return { contextoId, titulo, chamadas, evidencias: evidence(evidencias), custoEstimado: cost(custoEstimado) };
}

export function projectRecurrenceOpportunities(body, companyId, period, contextId) {
  requireValid(body?.empresaId === companyId && body.fonte === 'AI_USAGE_LOGS'
    && typeof body.versaoRegra === 'string' && count(body.minimoChamadas) && body.minimoChamadas > 0
    && (body.origemLimiar === 'PADRAO' || body.origemLimiar === 'CONFIGURADO'));
  const { periodo, fonte, versaoRegra, minimoChamadas, origemLimiar, cobertura } = body;
  const start = periodo?.inicioInclusivo;
  const end = periodo?.fimExclusivo;
  requireValid(typeof start === 'string' && typeof end === 'string' && start.endsWith('Z') && end.endsWith('Z')
    && Date.parse(start) <= Date.parse(end) && (period === undefined || start.slice(0, 10) === period));
  requireValid(count(cobertura?.chamadasElegiveis) && count(cobertura?.chamadasContextualizadas)
    && cobertura.chamadasContextualizadas <= cobertura.chamadasElegiveis);

  const scope = {
    empresaId: companyId,
    periodo: { inicioInclusivo: start, fimExclusivo: end },
    fonte,
    versaoRegra,
    minimoChamadas,
    origemLimiar,
    cobertura: {
      chamadasElegiveis: cobertura.chamadasElegiveis,
      chamadasContextualizadas: cobertura.chamadasContextualizadas,
    },
  };

  if (contextId === undefined) {
    requireValid(STATES.has(body.estado) && Array.isArray(body.oportunidades)
      && (body.estado === 'OPORTUNIDADE_DISPONIVEL') === (body.oportunidades.length > 0));
    return { ...scope, estado: body.estado, oportunidades: body.oportunidades.map(summary) };
  }

  const oportunidade = body.oportunidade;
  const item = summary(oportunidade);
  const { proposta, justificativa, limitacoes } = oportunidade;
  requireValid(item.contextoId === contextId
    && proposta?.tipo === 'SKILL_CORPORATIVA' && typeof proposta.acao === 'string'
    && typeof justificativa === 'string' && Array.isArray(limitacoes)
    && limitacoes.every((value) => typeof value === 'string'));
  return {
    ...scope,
    oportunidade: {
      ...item,
      evidencias: item.evidencias, custoEstimado: item.custoEstimado,
      proposta: { tipo: proposta.tipo, acao: proposta.acao },
      justificativa,
      limitacoes,
    },
  };
}
