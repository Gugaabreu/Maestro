const STATES = new Set(['OPORTUNIDADE_DISPONIVEL', 'NENHUMA_OPORTUNIDADE', 'DADOS_INSUFICIENTES']);
const CONTEXT_ID = /^[a-f0-9]{64}$/;

function requireValid(condition) {
  if (!condition) throw new TypeError('Resposta de oportunidades de recorrência incompatível.');
}

function count(value) {
  return Number.isSafeInteger(value) && value >= 0;
}

function summary({ contextoId, titulo, chamadas }) {
  requireValid(typeof contextoId === 'string' && CONTEXT_ID.test(contextoId)
    && typeof titulo === 'string' && titulo.length > 0 && count(chamadas));
  return { contextoId, titulo, chamadas };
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
  const { evidencias, proposta, justificativa, limitacoes } = oportunidade;
  requireValid(item.contextoId === contextId && count(evidencias?.registrosConsolidados)
    && proposta?.tipo === 'SKILL_CORPORATIVA' && typeof proposta.acao === 'string'
    && typeof justificativa === 'string' && Array.isArray(limitacoes)
    && limitacoes.every((value) => typeof value === 'string'));
  return {
    ...scope,
    oportunidade: {
      ...item,
      evidencias: { registrosConsolidados: evidencias.registrosConsolidados },
      proposta: { tipo: proposta.tipo, acao: proposta.acao },
      justificativa,
      limitacoes,
    },
  };
}
