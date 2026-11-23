import { useEffect, useState } from 'react';
import { LoaderCircle, Save } from 'lucide-react';
import { getRecurrenceSettings, saveRecurrenceSettings, simulateRecurrence, type RecurrenceSimulation } from '../../services/ranking';
import { useAnalysisFilters } from '../../store/analysisFilters';

export function RecurrenceAgentSettings() {
  const referenceMonth = useAnalysisFilters(state => state.referenceMonth);
  const [minimum, setMinimum] = useState(10);
  const [cost, setCost] = useState('');
  const [reduction, setReduction] = useState('');
  const [busy, setBusy] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);
  const [period, setPeriod] = useState(`${referenceMonth}-01`);
  const [simulation, setSimulation] = useState<RecurrenceSimulation | null>(null);
  const [simulating, setSimulating] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    getRecurrenceSettings(controller.signal).then((value) => {
      setMinimum(value.minimoChamadas);
      setCost(value.custoCriacaoSolucaoUsd == null ? '' : String(value.custoCriacaoSolucaoUsd));
      setReduction(value.reducaoEsperadaPercentual == null ? '' : String(value.reducaoEsperadaPercentual));
    }).catch(() => { if (!controller.signal.aborted) setError('Não foi possível carregar a configuração do agente.'); })
      .finally(() => { if (!controller.signal.aborted) setBusy(false); });
    return () => controller.abort();
  }, []);

  useEffect(() => setPeriod(`${referenceMonth}-01`), [referenceMonth]);

  async function save() {
    setSaving(true); setError(''); setSaved(false);
    try {
      await saveRecurrenceSettings({ minimoChamadas: minimum,
        custoCriacaoSolucaoUsd: cost === '' ? null : Number(cost),
        reducaoEsperadaPercentual: reduction === '' ? null : Number(reduction) });
      setSaved(true);
    } catch { setError('Não foi possível salvar. Confira o limite e os valores informados.'); }
    finally { setSaving(false); }
  }

  async function simulate() {
    setSimulating(true); setError(''); setSimulation(null);
    try { setSimulation(await simulateRecurrence(period, { minimoChamadas: minimum,
      custoCriacaoSolucaoUsd: cost === '' ? null : Number(cost),
      reducaoEsperadaPercentual: reduction === '' ? null : Number(reduction) })); }
    catch { setError('Não foi possível simular esse limiar neste período.'); }
    finally { setSimulating(false); }
  }

  return <section aria-labelledby="recurrence-settings-title" className="mt-6 rounded-2xl bg-white p-5 shadow-sm sm:p-7">
    <h2 id="recurrence-settings-title" className="font-poppins text-base font-semibold text-maestro-navy">Ativação do agente por repetição</h2>
    <p className="mt-1 text-sm text-slate-500">O Maestro conta os pedidos à IA concluídos e permitidos. Quando um grupo chega ao limite, ele aparece para você revisar.</p>
    {busy ? <p role="status" className="mt-4 flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={16} />Carregando configuração…</p> : <>
      <details className="mt-5 rounded-xl bg-[#f2f2f1] p-4 text-sm text-maestro-navy">
        <summary className="cursor-pointer font-semibold">Como usar o agente</summary>
        <div className="mt-4 grid items-center gap-4 md:grid-cols-[minmax(0,1fr)_180px]">
          <div className="relative rounded-2xl bg-white/80 p-4 md:after:absolute md:after:right-[-7px] md:after:top-8 md:after:h-4 md:after:w-4 md:after:rotate-45 md:after:bg-white/80 md:after:content-['']">
            <ol className="list-decimal space-y-2 pl-5 leading-6 text-slate-600">
              <li>Escolha quantos pedidos repetidos devem chamar sua atenção.</li>
              <li>Use <strong>Simular</strong> para ver quantos grupos apareceriam no mês. Isso não salva a mudança.</li>
              <li>Salve. Depois, abra <strong>Recomendações do agente</strong> para revisar os grupos e conversar com a equipe.</li>
            </ol>
            <p className="mt-3 border-t border-slate-100 pt-3 text-slate-600">O Maestro não cria soluções sozinho: ele aponta onde vale investigar.</p>
          </div>
          <div className="mx-auto flex h-40 w-40 items-center justify-center rounded-full bg-[#dce9bd] md:h-44 md:w-44">
            <img src="/Maestro_recomendar2.png" alt="Maestro, mascote do agente, pronto para orientar" className="h-full w-full object-contain" />
          </div>
        </div>
      </details>
      <div className="mt-5 grid gap-4 md:grid-cols-3">
        <label className="text-sm font-semibold text-maestro-navy">Avisar a partir de quantos pedidos?
          <input type="number" min={1} max={100000} step={1} value={minimum} onChange={(e) => { setMinimum(Number(e.target.value)); setSaved(false); }} className="mt-2 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          <span className="mt-1 block text-xs font-normal text-slate-500">Padrão atual: 10 chamadas.</span>
        </label>
        <label className="text-sm font-semibold text-maestro-navy">Quanto custaria criar a solução? (USD)
          <input type="number" min={0} step="0.01" value={cost} onChange={(e) => { setCost(e.target.value); setSaved(false); }} placeholder="Sem valor definido" className="mt-2 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          <span className="mt-1 block text-xs font-normal text-slate-500">Informe uma estimativa da empresa.</span>
        </label>
        <label className="text-sm font-semibold text-maestro-navy">Quanto espera reduzir do custo das chamadas? (%)
          <input type="number" min="0.01" max={100} step="0.01" value={reduction} onChange={(e) => { setReduction(e.target.value); setSaved(false); }} placeholder="Sem valor definido" className="mt-2 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          <span className="mt-1 block text-xs font-normal text-slate-500">É uma previsão informada pela empresa.</span>
        </label>
      </div>
      <details className="mt-4 rounded-xl bg-amber-50 p-4 text-sm text-amber-900">
        <summary className="cursor-pointer font-semibold">Como funciona a estimativa em dinheiro?</summary>
        <p className="mt-3 leading-6">Para fazer a conta, precisamos saber quanto custaria criar a solução, quanto a empresa espera reduzir o gasto e os preços e tokens dos modelos usados. Se faltar algum dado, mostramos só quantos grupos e pedidos seriam afetados. O valor, quando aparece, é uma previsão — não dinheiro já economizado.</p>
      </details>
      <div className="mt-5 border-t border-slate-100 pt-5">
        <h3 className="font-semibold text-maestro-navy">Simular outro limiar</h3>
        <p className="mt-1 text-sm text-slate-500">Veja quantos grupos e pedidos chegariam ao limite no mês escolhido. A simulação não salva a configuração.</p>
        <div className="mt-3 flex flex-wrap items-end gap-3">
          <label className="text-sm font-medium text-maestro-navy">Mês de referência
            <input type="month" value={period.slice(0, 7)} onChange={(event) => setPeriod(`${event.target.value}-01`)} className="mt-1 block min-h-11 rounded-lg border border-slate-200 bg-white px-3" />
          </label>
          <button type="button" onClick={() => void simulate()} disabled={simulating || busy} className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-maestro-teal px-4 text-sm font-semibold text-maestro-teal disabled:opacity-50">{simulating && <LoaderCircle className="animate-spin" size={16} />}Simular</button>
        </div>
        {simulation && <div role="status" className="mt-4 rounded-xl bg-[#f2f2f1] p-4 text-sm text-maestro-navy">
          <p><strong>{new Intl.NumberFormat('pt-BR').format(simulation.contextosAtivados)}</strong> combinações de projeto e aplicativo atingiram o limite, somando <strong>{new Intl.NumberFormat('pt-BR').format(simulation.chamadasNosContextos)}</strong> pedidos no mês.</p>
          <p className="mt-2 leading-6 text-slate-600">Exemplo: “Projeto Atlas + GitHub Copilot” é uma combinação. Se ela atingir o limite configurado, conta como uma. O Maestro não está dizendo que reconheceu uma tarefa específica pelo conteúdo dos pedidos.</p>
          {simulation.estadoEconomico === 'DISPONIVEL' && <p className="mt-2">Depois de descontar o custo de criação da redução prevista, o saldo estimado seria <strong>{new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD' }).format(simulation.saldoEstimadoUsd ?? 0)}</strong>.</p>}
          {simulation.estadoEconomico === 'PREMISSAS_INCOMPLETAS' && <p className="mt-2 text-slate-600">A conta em dinheiro não pode ser feita ainda. Informe quanto custaria criar a solução e quanto espera reduzir o gasto.</p>}
          {simulation.estadoEconomico === 'PRECOS_OU_TOKENS_INCOMPLETOS' && <p className="mt-2 text-slate-600">A conta em dinheiro não pode ser feita porque faltam tokens ou preços de alguns modelos. A quantidade de grupos e pedidos continua válida.</p>}
          {simulation.estadoEconomico === 'SEM_CONTEXTOS_ATIVADOS' && <p className="mt-2 text-slate-600">Nenhum contexto alcançaria esse limiar neste mês.</p>}
        </div>}
      </div>
      {error && <p role="alert" className="mt-3 text-sm text-rose-700">{error}</p>}{saved && <p role="status" className="mt-3 text-sm text-emerald-700">Configuração salva.</p>}
      <div className="mt-4 flex justify-end"><button type="button" onClick={() => void save()} disabled={saving} className="inline-flex min-h-11 items-center gap-2 rounded-lg bg-maestro-navy px-5 text-sm font-semibold text-white disabled:opacity-50">{saving ? <LoaderCircle className="animate-spin" size={16} /> : <Save size={16} />}Salvar configuração</button></div>
    </>}
  </section>;
}
