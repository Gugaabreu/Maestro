import { useEffect, useMemo, useState } from 'react';
import { getTaskOutcomes, type TaskOutcomeRow, type TaskOutcomes } from '../../services/taskOutcomes';
import { firstMonth } from '../../store/analysisFilters';
import { compareTaskOutcomes } from './taskOutcomeComparison';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const names: Record<string, string> = {
  RELATORIO_ANALITICO: 'Relatório analítico',
  VALIDACAO_DE_DADOS: 'Validação de dados',
  CONSULTA_DE_INDICADORES: 'Consulta de indicadores',
};
const label = (value: string) => names[value] ?? value.replaceAll('_', ' ').toLowerCase();

function aggregate(rows: TaskOutcomeRow[]) {
  const tasks = rows.reduce((sum, row) => sum + row.tarefas, 0);
  const approved = rows.reduce((sum, row) => sum + row.aprovadas, 0);
  return { tasks, approved };
}

export function TaskOutcomesPanel({ companyId, departmentId, referenceMonth, months }: { companyId: string; departmentId: string; referenceMonth: string; months: number }) {
  const [data, setData] = useState<TaskOutcomes | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [retry, setRetry] = useState(0);
  const [kind, setKind] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true); setError(false); setData(null);
    getTaskOutcomes(companyId, firstMonth(referenceMonth, months), referenceMonth, controller.signal)
      .then(value => { if (!controller.signal.aborted) setData(value); })
      .catch(() => { if (!controller.signal.aborted) setError(true); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [companyId, referenceMonth, months, retry]);

  const scoped = useMemo(() => data?.linhas.filter(row => !departmentId || row.departamentoId === departmentId) ?? [], [data, departmentId]);
  const kinds = useMemo(() => [...new Set(scoped.map(row => `${row.tipoTarefa}|${row.complexidade}`))].sort(), [scoped]);
  const normalize = (value: string) => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  const matches = kinds.filter(value => normalize(value.split('|').map(label).join(' ')).includes(normalize(search.trim())));
  const lastPage = Math.max(0, Math.ceil(matches.length / 6) - 1);
  const currentPage = Math.min(page, lastPage);
  const visibleKinds = matches.slice(currentPage * 6, currentPage * 6 + 6);
  const chosen = kinds.includes(kind) ? kind : kinds[0];
  const rows = scoped.filter(row => `${row.tipoTarefa}|${row.complexidade}` === chosen);
  const comparison = compareTaskOutcomes(rows);
  const sourceTypes = new Set(rows.map(row => row.origem));
  const { without, withAi } = comparison;
  const maxMinutes = Math.max(without.minutesPerApproved ?? 0, withAi.minutesPerApproved ?? 0, 1);
  const variation = comparison.variationPercent;
  const variationLabel = variation === null ? 'Comparação indisponível'
    : Math.abs(variation) < 0.05 ? 'Tempo semelhante'
      : `${number.format(Math.abs(variation))}% ${variation < 0 ? 'menos' : 'mais'} tempo`;

  return <section className="mt-9" aria-labelledby="task-outcomes-title">
    <div className="mb-4 flex flex-wrap items-end justify-between gap-3"><div className="flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">06.</span><h2 id="task-outcomes-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Como a IA participa das entregas?</h2></div></div>
    <div className="rounded-2xl bg-white p-6">
      {loading && <p role="status" className="text-sm text-slate-600">Carregando resultados das tarefas…</p>}
      {error && <div role="alert" className="flex flex-wrap items-center gap-3 text-sm text-rose-700">Não foi possível carregar os resultados.<button type="button" onClick={() => setRetry(value => value + 1)} className="rounded-lg border px-3 py-2 font-semibold">Tentar novamente</button></div>}
      {!loading && !error && !rows.length && <p className="text-sm text-slate-600">Não há tarefas registradas para o recorte selecionado.</p>}
      {!loading && !error && rows.length > 0 && <>
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div><h3 className="font-poppins text-lg font-semibold text-maestro-navy">Explore os tipos de entrega</h3><p className="mt-1 text-sm text-slate-600">Escolha um grupo para comparar tempo, consumo e aprovação.</p></div>
          <label className="w-full text-xs text-slate-600 sm:w-72">Buscar tipo de entrega<input type="search" value={search} onChange={event => { setSearch(event.target.value); setPage(0); }} placeholder="Ex.: relatório, validação…" className="mt-1 block min-h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm text-maestro-navy focus:outline-none focus:ring-2 focus:ring-maestro-teal" /></label>
        </div>
        <div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3" aria-label="Grupos de tarefas">
          {visibleKinds.map(value => {
            const [type, complexity] = value.split('|');
            const group = scoped.filter(row => `${row.tipoTarefa}|${row.complexidade}` === value);
            const total = aggregate(group);
            const selected = value === chosen;
            return <button key={value} type="button" aria-pressed={selected} onClick={() => setKind(value)} className={`rounded-xl border p-4 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-maestro-teal ${selected ? 'border-maestro-teal bg-[#003b37] text-white' : 'border-slate-200 bg-white text-maestro-navy hover:border-maestro-teal hover:bg-[#f2f7f5]'}`}>
              <span className={`text-xs capitalize ${selected ? 'text-[#dce9bd]' : 'text-slate-500'}`}>{label(complexity)}</span>
              <strong className="mt-2 block font-poppins text-base">{label(type)}</strong>
              <span className={`mt-3 block text-xs ${selected ? 'text-white/80' : 'text-slate-600'}`}>{total.tasks} tarefas · {total.approved} aprovadas</span>
              <span className={`mt-3 block text-xs font-semibold ${selected ? 'text-[#ffbc11]' : 'text-maestro-teal'}`}>{selected ? 'Em comparação' : 'Comparar →'}</span>
            </button>;
          })}
        </div>
        {matches.length === 0 && <p role="status" className="mt-4 text-sm text-slate-500">Nenhum grupo encontrado. Tente outro termo.</p>}
        {matches.length > 6 && <div className="mt-3 flex items-center justify-end gap-3 text-sm"><button type="button" disabled={currentPage === 0} onClick={() => setPage(currentPage - 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">Anterior</button><span className="text-xs text-slate-500">{currentPage + 1} de {lastPage + 1}</span><button type="button" disabled={currentPage === lastPage} onClick={() => setPage(currentPage + 1)} className="rounded-lg border px-3 py-2 disabled:opacity-40">Próxima</button></div>}
        <div className="mt-7 border-t border-slate-100 pt-5"><h3 className="font-poppins text-lg font-semibold text-maestro-navy">{chosen?.split('|').map(label).join(' · ')}</h3><p className="mt-1 text-xs text-slate-500">Comparação entre tarefas do mesmo tipo e complexidade · {firstMonth(referenceMonth, months)} a {referenceMonth}. <span>Fonte: {sourceTypes.size > 1 ? 'mista' : sourceTypes.has('DEMONSTRACAO_SINTETICA') ? 'demonstração' : 'sistema de trabalho integrado'}.</span></p></div>
        <div className="mt-5 rounded-xl border border-[#cbded9] bg-[#f2f7f5] p-5" aria-label="Indicador de tempo por entrega aprovada">
          <p className="text-xs font-semibold uppercase tracking-wider text-maestro-teal">Variação observada · tempo por entrega aprovada</p>
          <strong className="mt-2 block font-poppins text-3xl text-maestro-navy">{variationLabel}</strong>
          <p className="mt-2 text-sm text-slate-700">{variation === null
            ? comparison.mixedSources ? 'Os registros de demonstração e integração não são combinados em um único indicador.' : 'São necessárias tarefas aprovadas com e sem IA para os mesmos colaboradores.'
            : `Sem IA: ${number.format(without.minutesPerApproved!)} min · Com IA: ${number.format(withAi.minutesPerApproved!)} min por entrega aprovada.`}</p>
          <p className="mt-3 text-xs text-slate-600">{comparison.pairCount} {comparison.pairCount === 1 ? 'par comparável' : 'pares comparáveis'} · {without.tasks + withAi.tasks} tarefa(s) incluída(s){comparison.excludedTasks > 0 ? ` · ${comparison.excludedTasks} tarefa(s) fora da comparação` : ''}.</p>
          <p className="mt-2 text-xs leading-5 text-slate-500">Mesmo colaborador, departamento, tipo, complexidade e origem dos dados. Soma de todos os minutos, inclusive tarefas não aprovadas, dividida pelas entregas aprovadas. Comparação observacional; não demonstra que a IA causou a diferença.</p>
        </div>
        {comparison.pairCount > 0 && !comparison.mixedSources && <>
          <div className="mt-6 grid gap-4 md:grid-cols-2">{([{ title: 'Sem IA', result: without, accent: 'bg-slate-300' }, { title: 'Com IA', result: withAi, accent: 'bg-[#ffbc11]' }] as const).map(({ title, result, accent }) => <div key={title} className="rounded-xl bg-[#f2f2f1] p-5"><p className="font-semibold text-maestro-navy">{title}</p><p className="mt-1 text-xs text-slate-600">{result.tasks} tarefa(s) · {result.approved} aprovada(s)</p><strong className="mt-5 block font-poppins text-2xl text-maestro-navy">{result.minutesPerApproved === null ? '—' : `${number.format(result.minutesPerApproved)} min`}</strong><p className="text-xs text-slate-600">Tempo por entrega aprovada</p><div className="mt-3 h-3 rounded-full bg-white" aria-hidden="true"><div className={`h-3 rounded-full ${accent}`} style={{ width: `${result.minutesPerApproved === null ? 0 : result.minutesPerApproved / maxMinutes * 100}%` }}/></div><p className="mt-4 border-t border-slate-200 pt-3 text-sm text-slate-700">Aprovação: {result.tasks ? number.format(result.approved / result.tasks * 100) : '—'}%{result.tokensPerApproved !== null ? ` · ${number.format(result.tokensPerApproved)} tokens por aprovada` : ''}</p></div>)}</div>
          <p className="mt-2 text-xs text-slate-500">As barras usam a mesma escala e apenas os registros comparáveis.</p>
        </>}
        <div className="mt-6 overflow-x-auto"><table className="min-w-full text-left text-sm"><thead><tr className="border-b text-xs text-slate-500"><th className="py-3 pr-4">Colaborador</th><th className="py-3 pr-4">Uso de IA</th><th className="py-3 pr-4">Aprovadas / tarefas</th><th className="py-3 pr-4">Tempo por entrega aprovada</th><th className="py-3">Tokens por aprovada</th></tr></thead><tbody>{rows.map(row => <tr key={`${row.departamentoId}-${row.colaboradorId}-${row.origem}-${row.comIa}`} className="border-b last:border-0"><td className="py-3 pr-4 font-medium text-maestro-navy">{row.colaboradorNome}</td><td className="py-3 pr-4">{row.comIa ? 'Com IA' : 'Sem IA'}</td><td className="py-3 pr-4">{row.aprovadas} / {row.tarefas}</td><td className="py-3 pr-4">{row.aprovadas ? number.format(row.minutosTotais / row.aprovadas) : '—'}</td><td className="py-3">{row.tokensPorAprovada === null ? '—' : number.format(row.tokensPorAprovada)}</td></tr>)}</tbody></table><p className="mt-2 text-xs text-slate-500">A tabela inclui todos os registros do tipo; o indicador e as barras usam apenas os pares comparáveis.</p></div>
      </>}
    </div>
  </section>;
}
