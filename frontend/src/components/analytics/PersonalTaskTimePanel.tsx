import { useEffect, useMemo, useState } from 'react';
import { getPersonalTaskOutcomes, type PersonalTaskOutcome } from '../../services/taskOutcomes';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });
const taskNames: Record<string, string> = {
  RELATORIO_ANALITICO: 'Relatório analítico',
  VALIDACAO_DE_DADOS: 'Validação de dados',
  CONSULTA_DE_INDICADORES: 'Consulta de indicadores',
};
const complexityNames: Record<string, string> = {
  SIMPLES: 'simples', INTERMEDIARIA: 'intermediária', COMPLEXA: 'complexa',
};

function median(values: number[]) {
  if (!values.length) return null;
  const sorted = [...values].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
}

function duration(minutes: number) {
  const rounded = Math.round(minutes);
  const hours = Math.floor(rounded / 60);
  const rest = rounded % 60;
  return hours ? `${hours}h ${String(rest).padStart(2, '0')}min` : `${rest}min`;
}

export function PersonalTaskTimePanel({ companyId, startMonth, endMonth }: {
  companyId: string; startMonth: string; endMonth: string;
}) {
  const [tasks, setTasks] = useState<PersonalTaskOutcome[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [retry, setRetry] = useState(0);
  const [selected, setSelected] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true); setError(false); setTasks([]);
    getPersonalTaskOutcomes(companyId, startMonth, endMonth, controller.signal)
      .then(result => { if (!controller.signal.aborted) setTasks(result.tarefas); })
      .catch(() => { if (!controller.signal.aborted) setError(true); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [companyId, startMonth, endMonth, retry]);

  const groups = useMemo(() => [...new Set(tasks.map(task => JSON.stringify([
    task.tipoTarefa, task.complexidade, task.origem,
  ])))].sort(), [tasks]);
  const chosen = groups.includes(selected) ? selected : groups[0];
  const current = tasks.filter(task => JSON.stringify([task.tipoTarefa, task.complexidade, task.origem]) === chosen);
  const without = current.filter(task => !task.comIa);
  const withAi = current.filter(task => task.comIa);
  const withoutApproved = without.filter(task => task.aprovada);
  const withApproved = withAi.filter(task => task.aprovada);
  const withoutMedian = median(withoutApproved.map(task => task.minutos));
  const withMedian = median(withApproved.map(task => task.minutos));
  const comparable = withoutMedian !== null && withMedian !== null;
  const difference = comparable ? withoutMedian - withMedian : null;
  const maximum = Math.max(withoutMedian ?? 0, withMedian ?? 0, 1);

  return <section className="mt-9" aria-labelledby="personal-task-time-title">
    <h2 id="personal-task-time-title" className="font-poppins text-2xl font-semibold text-maestro-navy">Tempo por tarefa</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <p className="text-sm text-slate-600">Compare suas entregas aprovadas do mesmo tipo e complexidade, com e sem IA.</p>
      {loading ? <p role="status" className="mt-5 text-sm text-slate-500">Carregando tarefas…</p>
        : error ? <p role="alert" className="mt-5 text-sm text-rose-700">Não foi possível carregar suas tarefas. <button type="button" className="font-semibold underline" onClick={() => setRetry(value => value + 1)}>Tentar novamente</button></p>
          : !groups.length ? <p className="mt-5 text-sm text-slate-500">Não há tarefas registradas para você neste período.</p>
            : <>
              <label className="mt-5 block max-w-md text-sm font-medium text-maestro-navy">Tipo de tarefa e complexidade
                <select value={chosen} onChange={event => setSelected(event.target.value)} className="mt-2 block w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm">
                  {groups.map(group => { const [type, complexity, origin] = JSON.parse(group) as string[]; return <option key={group} value={group}>{taskNames[type] ?? type.replaceAll('_', ' ')} · {complexityNames[complexity] ?? complexity.toLowerCase()}{origin === 'DEMONSTRACAO_SINTETICA' ? ' · demonstração' : ''}</option>; })}
                </select>
              </label>
              {!comparable ? <p className="mt-5 text-sm text-slate-600">Ainda não há entregas aprovadas comparáveis com e sem IA para esta tarefa.</p>
                : <>
                  <div className="mt-6 grid gap-5 sm:grid-cols-2">
                    {([{ title: 'Sem IA', records: without, approved: withoutApproved, value: withoutMedian!, color: 'bg-slate-400' },
                      { title: 'Com IA', records: withAi, approved: withApproved, value: withMedian!, color: 'bg-maestro-yellow' }] as const).map(item => <div key={item.title} className="rounded-xl bg-[#f2f2f1] p-5">
                        <p className="text-sm font-semibold text-maestro-navy">{item.title}</p>
                        <strong className="mt-3 block font-poppins text-2xl text-maestro-navy">{duration(item.value)}</strong>
                        <p className="mt-1 text-xs text-slate-600">Mediana · {number.format(item.approved.length)} aprovada(s) de {number.format(item.records.length)} tarefa(s)</p>
                        <div className="mt-4 h-2.5 rounded-full bg-white" aria-hidden="true"><div className={`h-full rounded-full ${item.color}`} style={{ width: `${item.value / maximum * 100}%` }}/></div>
                      </div>)}
                  </div>
                  <p className="mt-5 text-sm font-semibold text-maestro-navy">{difference! > 0 ? `${duration(difference!)} a menos por entrega com IA` : difference! < 0 ? `${duration(-difference!)} a mais por entrega com IA` : 'Tempo mediano igual nos dois grupos'}</p>
                 
                </>}
              <p className="mt-5 border-t border-slate-100 pt-4 text-xs leading-5 text-slate-500">Fonte: tarefas registradas no sistema de trabalho. A diferença observada não prova que a IA causou a mudança no tempo.</p>
            </>}
    </div>
  </section>;
}
