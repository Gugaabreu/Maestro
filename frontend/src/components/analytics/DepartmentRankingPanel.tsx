import { useEffect, useState } from 'react';
import { LoaderCircle, Trophy } from 'lucide-react';
import { ApiError } from '../../services/api';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { getCompanyAdminRanking, getManagerRanking, type DepartmentRanking } from '../../services/ranking';
import type { DashboardPeriod } from '../../services/dashboards';
import { rankingDisplayScore } from './rankingDisplayScore';

const RANKING_METRIC_LABELS: Record<string, string> = {
  'MET-03': 'Tokens por chamada',
  'MET-04': 'Taxa de sucesso',
  'MET-09': 'Chamadas fora das regras de uso',
};

const RANKING_WEIGHT_KEYS = {
  'MET-03': 'met03',
  'MET-04': 'met04',
  'MET-09': 'met09',
} as const;

function metricDirection(direction: 'MAIOR_MELHOR' | 'MENOR_MELHOR') {
  return direction === 'MAIOR_MELHOR' ? 'Maior é melhor' : 'Menor é melhor';
}

function message(error: unknown) {
  return error instanceof ApiError ? error.message : 'Ocorreu um erro inesperado.';
}

async function listAllActiveDepartments(signal: AbortSignal) {
  const departments: DepartmentRecord[] = [];
  let page = 0;
  let totalPages = 1;
  while (page < totalPages) {
    const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, signal);
    departments.push(...result.itens.filter((department) => department.ativo));
    totalPages = result.totalPaginas;
    page += 1;
  }
  return departments;
}

interface DepartmentRankingPanelProps {
  mode: 'manager' | 'company-admin';
  period: DashboardPeriod;
  departmentId?: string;
}

export function DepartmentRankingPanel({ mode, period, departmentId: controlledDepartmentId }: DepartmentRankingPanelProps) {
  const isAdmin = mode === 'company-admin';
  const isDepartmentControlled = controlledDepartmentId !== undefined;
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [localDepartmentId, setLocalDepartmentId] = useState('');
  const departmentId = controlledDepartmentId ?? localDepartmentId;
  const [ranking, setRanking] = useState<DepartmentRanking | null>(null);
  const [loading, setLoading] = useState(true);
  const [departmentsError, setDepartmentsError] = useState('');
  const [rankingError, setRankingError] = useState('');

  useEffect(() => {
    if (!isAdmin || isDepartmentControlled) return;
    const controller = new AbortController();
    listAllActiveDepartments(controller.signal)
      .then((active) => {
        if (controller.signal.aborted) return;
        setDepartments(active);
        setLocalDepartmentId((current) => current || active[0]?.id || '');
      })
      .catch((caught: unknown) => {
        if (!controller.signal.aborted) setDepartmentsError(message(caught));
      });
    return () => controller.abort();
  }, [isAdmin, isDepartmentControlled]);

  useEffect(() => {
    const controller = new AbortController();
    let stopped = false;
    setLoading(true);
    setRankingError('');
    setRanking(null);
    const rankingRequest = isAdmin
      ? departmentId ? getCompanyAdminRanking(period, departmentId, controller.signal) : Promise.resolve(null)
      : getManagerRanking(period, controller.signal);
    rankingRequest.then((loadedRanking) => {
      if (stopped) return;
      setRanking(loadedRanking);
    }).catch((caught: unknown) => {
      if (!stopped) setRankingError(message(caught));
    }).finally(() => {
      if (!stopped) setLoading(false);
    });
    return () => { stopped = true; controller.abort(); };
  }, [isAdmin, period, departmentId]);

  const top = ranking?.colaboradores.filter((person) => person.dentroDoTop) ?? [];
  const eligible = ranking?.colaboradores.filter((person) => person.estadoDados === 'ELEGIVEL') ?? [];
  const insufficient = ranking?.colaboradores.filter((person) => person.estadoDados !== 'ELEGIVEL').length ?? 0;
  const total = ranking?.colaboradores.length ?? 0;

  return (
    <section aria-labelledby="department-ranking-title" className="mt-6 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <header className="flex items-start gap-3">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-amber-50 text-amber-700"><Trophy size={19} aria-hidden="true" /></span>
        <div>
          <h2 id="department-ranking-title" className="font-poppins text-xl font-semibold text-maestro-navy">Ranking do departamento</h2>
          <p className="mt-1 text-sm text-slate-500">Calculado pela API para o mesmo período selecionado no dashboard.</p>
        </div>
      </header>

      {isAdmin && !isDepartmentControlled && (
        <div className="mt-5">
          <label className="text-sm font-semibold text-slate-700">Departamento
            <select value={departmentId} onChange={(event) => setLocalDepartmentId(event.target.value)} className="mt-1 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" disabled={!departments.length}>
              {departments.length === 0 ? <option value="">Nenhum departamento ativo disponível</option> : departments.map((department) => <option key={department.id} value={department.id}>{department.nome}</option>)}
            </select>
          </label>
        </div>
      )}

      {departmentsError && <p role="alert" className="mt-4 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">Não foi possível carregar os departamentos: {departmentsError}</p>}
      {rankingError && <p role="alert" className="mt-4 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">Não foi possível carregar o ranking: {rankingError}</p>}
      {loading ? <div role="status" className="mt-5 flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={17} className="animate-spin" />Carregando ranking…</div>
        : ranking ? <>
          <div className="mt-5 flex flex-wrap gap-x-5 gap-y-2 text-xs text-slate-500">
            <span>Período: {new Date(ranking.periodo.inicioInclusivo).toLocaleDateString('pt-BR')} – {new Date(new Date(ranking.periodo.fimExclusivo).getTime() - 86400000).toLocaleDateString('pt-BR')}</span>
            <span>Regra: Top {ranking.quantidadePosicoes}; maiores pontuações padronizadas ficam acima.</span>
            <span>Cobertura do ranking: {eligible.length} de {total} colaborador(es) elegível(is).</span>
            <span>O ranking considera todas as ferramentas registradas no período.</span>
          </div>

          <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-4">
            <h3 className="text-sm font-semibold text-maestro-navy">Como a pontuação é formada</h3>
            <p className="mt-1 text-xs leading-5 text-slate-600">
              A API compara os colaboradores deste departamento no mesmo período, padroniza cada métrica pela média e pelo desvio padrão e calcula a média ponderada. Dados ausentes não viram zero.
            </p>
            <ul aria-label="Métricas pontuadas no ranking" className="mt-3 grid gap-2 md:grid-cols-3">
              {ranking.metricas.map((metric) => {
                const weightKey = RANKING_WEIGHT_KEYS[metric.metricId as keyof typeof RANKING_WEIGHT_KEYS];
                return (
                  <li key={metric.metricId} className="rounded-lg border border-slate-200 bg-white p-3 text-xs text-slate-600">
                    <strong className="block text-sm text-maestro-navy">{metric.metricId} · {RANKING_METRIC_LABELS[metric.metricId] ?? metric.metricId}</strong>
                    <span className="mt-1 block">{metricDirection(metric.direcao)} · Peso {weightKey ? ranking.pesos[weightKey] : 'não informado'}</span>
                  </li>
                );
              })}
            </ul>
            <p className="mt-3 text-xs text-slate-500">
              {ranking.pesos.configurado ? 'Os pesos foram definidos pelo Admin da Empresa.' : 'A empresa ainda não configurou os pesos; a API usa o padrão 3 / 3 / 3.'}
              {' '}MET-01 · Chamadas de IA aparece apenas como contexto no dashboard e não altera a pontuação.
            </p>
          </div>

          {top.length ? <ol className="mt-3 divide-y divide-slate-100 rounded-xl border border-slate-200">
            {top.map((person) => (
              <li key={person.funcionarioId} className="flex items-center justify-between gap-3 px-4 py-3">
                <div className="flex items-center gap-3"><span className="flex h-8 w-8 items-center justify-center rounded-full bg-amber-50 text-sm font-bold text-amber-700">{person.posicao}</span><span className="text-sm font-semibold text-maestro-navy">{person.nome ?? person.funcionarioId}</span></div>
                <span className="text-xs tabular-nums text-slate-500">Índice relativo {rankingDisplayScore(ranking, person.pontuacaoFinal) ?? '—'} / 100</span>
              </li>
            ))}
          </ol> : <p role="status" className="mt-4 rounded-lg bg-slate-50 p-4 text-sm text-slate-600">Ainda não há colaboradores elegíveis para o ranking neste período.</p>}
          {top.length > 0 && <p className="mt-2 text-xs text-slate-500">Escala relativa ao departamento e período; não mede produtividade. “—” indica pontuações iguais.</p>}
          {insufficient > 0 && <p className="mt-3 text-xs text-slate-500">{insufficient} colaborador(es) não aparecem no ranking por falta de dados completos em MET-03, MET-04 ou MET-09.</p>}
          {eligible.length === 1 && <p className="mt-2 text-xs text-slate-500">Este é o único colaborador elegível no departamento neste período.</p>}
        </> : !rankingError && !departmentsError && <p role="status" className="mt-4 text-sm text-slate-500">Selecione um departamento para ver o ranking.</p>}
    </section>
  );
}
