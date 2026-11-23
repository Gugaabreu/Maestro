import { useEffect, useState, type ReactNode } from 'react';
import { ArrowRight, FileSearch, Lightbulb, RotateCcw, Sparkles, TriangleAlert } from 'lucide-react';
import { AppShell } from '../../components/layout/AppShell';
import { getRecurrenceDetail, getRecurrenceOpportunities, type RecurrenceDetail, type RecurrenceList } from '../../services/recurrenceOpportunities';
import { useAuthStore } from '../../store/authStore';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { ProcessOpportunitiesDiagnostic } from './ProcessOpportunitiesPageDiagnostic';

const number = (value: number) => value.toLocaleString('pt-BR');

export function ProcessOpportunitiesPage() {
  const user = useAuthStore(state => state.user);
  if (!user) return null;
  return <AppShell user={user}><div className="mx-auto max-w-[1260px] pb-10"><Recommendations key={`${user.id}:${user.company?.id}`} /></div></AppShell>;
}

function Recommendations() {
  const month = useAnalysisFilters(state => state.referenceMonth);
  const [list, setList] = useState<RecurrenceList | null>(null);
  const [listError, setListError] = useState(false);
  const [loading, setLoading] = useState(true);
  const [selected, setSelected] = useState<string | null>(null);
  const [detail, setDetail] = useState<RecurrenceDetail | null>(null);
  const [detailError, setDetailError] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailAttempt, setDetailAttempt] = useState(0);
  const [attempt, setAttempt] = useState(0);
  const [diagnosticView, setDiagnosticView] = useState<'unopened' | 'open' | 'closed'>('unopened');
  const showDiagnostic = diagnosticView === 'open';

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setListError(false);
    setList(null);
    setSelected(null);
    setDetail(null);
    getRecurrenceOpportunities(month, controller.signal)
      .then(value => { if (!controller.signal.aborted) setList(value); })
      .catch(() => { if (!controller.signal.aborted) setListError(true); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [month, attempt]);

  useEffect(() => {
    if (!selected) return;
    const controller = new AbortController();
    setDetailLoading(true);
    setDetailError(false);
    setDetail(null);
    getRecurrenceDetail(selected, month, controller.signal)
      .then(value => { if (!controller.signal.aborted) setDetail(value); })
      .catch(() => { if (!controller.signal.aborted) setDetailError(true); })
      .finally(() => { if (!controller.signal.aborted) setDetailLoading(false); });
    return () => controller.abort();
  }, [selected, month, detailAttempt]);

  const opportunities = list?.oportunidades ?? [];
  const lead = opportunities.reduce<(typeof opportunities)[number] | null>((best, item) => !best || item.chamadas > best.chamadas ? item : best, null);
  return <>
    <header className="mb-6 flex flex-wrap items-end justify-between gap-5">
      <div><p className="text-xs font-semibold uppercase tracking-widest text-maestro-teal">Análises / Recomendações do agente</p><h1 className="mt-2 font-poppins text-3xl font-semibold text-maestro-navy">Oportunidades de uso de IA</h1><p className="mt-2 text-sm text-slate-600">O Maestro aponta grupos de pedidos frequentes para você revisar com a equipe.</p></div>
      <button
        type="button"
        aria-controls="diagnostico-processos"
        aria-expanded={showDiagnostic}
        onClick={() => setDiagnosticView(view => view === 'open' ? 'closed' : 'open')}
        className="rounded-lg border border-maestro-teal px-4 py-2 text-sm font-semibold text-maestro-teal"
      >
        {showDiagnostic ? 'Ocultar diagnóstico de processos' : 'Ver diagnóstico de processos (demonstração)'}
      </button>
    </header>
    <div id="diagnostico-processos" hidden={!showDiagnostic} className="mb-8">
      {diagnosticView !== 'unopened' && <ProcessOpportunitiesDiagnostic />}
    </div>
    <p className="mb-5 text-xs text-slate-500">Análise de toda a empresa no mês final selecionado. O filtro de departamento não se aplica a esta análise.{list && <> Limiar: {number(list.minimoChamadas)} chamadas ({list.origemLimiar === 'CONFIGURADO' ? 'definido pelo administrador' : 'padrão do sistema'}).</>}</p>
    <details className="group mb-6 rounded-2xl border border-slate-200 bg-white p-4">
      <summary className="cursor-pointer list-inside text-sm font-semibold text-maestro-navy marker:text-maestro-teal">Como o agente encontra uma repetição</summary>
      <div className="mt-4 grid items-center gap-4 md:grid-cols-[minmax(0,1fr)_160px]">
        <div className="relative rounded-2xl bg-[#f2f2f1] p-4 text-sm leading-6 text-slate-600 md:after:absolute md:after:right-[-7px] md:after:top-8 md:after:h-4 md:after:w-4 md:after:rotate-45 md:after:bg-[#f2f2f1] md:after:content-['']">
          Ele reúne, no mesmo mês, pedidos concluídos e permitidos que estão associados ao mesmo projeto e aplicativo. Esse conjunto é um <strong className="text-maestro-navy">grupo</strong>. Quando chega ao limite configurado, aparece nas oportunidades para você avaliar.
        </div>
        <div className="mx-auto flex h-36 w-36 items-center justify-center rounded-full bg-[#dce9bd]">
          <img src="/Maestro_recomendar2.png" alt="Maestro pronto para explicar como identifica grupos" className="h-full w-full object-contain" />
        </div>
      </div>
    </details>
    {loading && <p role="status" className="rounded-2xl bg-white p-8">Carregando oportunidades…</p>}
    {!loading && listError && <State icon={<TriangleAlert />} title="Não conseguimos carregar as oportunidades" description="Tente novamente para consultar este mês." retry={() => setAttempt(value => value + 1)} />}
    {!loading && list?.estado === 'DADOS_INSUFICIENTES' && <State icon={<FileSearch />} title="Nesse mês não encontramos nada" description={`${number(list.cobertura.chamadasContextualizadas)} de ${number(list.cobertura.chamadasElegiveis)} pedidos concluídos dentro das regras têm projeto e aplicativo identificados. A análise precisa de pelo menos ${list.minimoChamadas} pedidos para o mesmo projeto e aplicativo.`} />}
    {!loading && list?.estado === 'NENHUMA_OPORTUNIDADE' && <State icon={<Sparkles />} title="Nenhum grupo chegou ao limite neste mês" description="Os pedidos foram separados por projeto e aplicativo, mas nenhum grupo alcançou o número mínimo configurado. Escolha outro mês para consultar o histórico." />}
    {!loading && lead && list && <>
      <section className="grid gap-6 overflow-hidden rounded-3xl bg-[#003b37] p-7 text-white lg:grid-cols-[1fr_270px]" aria-label="Síntese das oportunidades">
        <div><p className="flex items-center gap-2 text-xs font-semibold uppercase tracking-widest text-[#dce9bd]"><Sparkles size={15} /> Síntese do agente Maestro</p><h2 className="mt-6 font-poppins text-3xl font-semibold">{opportunities.length} {opportunities.length === 1 ? 'contexto recorrente' : 'contextos recorrentes'} neste mês</h2><p className="mt-3 max-w-2xl text-sm leading-6 text-[#d1e4df]">O histórico agrupa pedidos concluídos dentro das regras por projeto e aplicativo. Confira com a equipe quais tarefas foram feitas e se há algo a melhorar.</p><a href="#oportunidades" className="mt-7 inline-flex items-center gap-2 rounded-xl bg-[#dce9bd] px-5 py-3 text-sm font-semibold text-maestro-navy">Examinar oportunidades <ArrowRight size={16} /></a></div>
        <div className="rounded-2xl bg-[#002c2b] p-5"><div className="flex items-center gap-3"><img src="/mascote-batuta-joy.png" alt="" className="h-12 w-12 object-contain" /><p className="flex items-center gap-2 text-xs font-semibold uppercase text-[#a5d7ce]"><Lightbulb size={16} /> Leitura do agente</p></div><p className="mt-3 text-sm leading-6">O grupo com mais uso soma {number(lead.chamadas)} pedidos concluídos dentro das regras neste mês.</p><p className="mt-5 border-t border-white/20 pt-4 text-xs text-[#a5d7ce]">{number(list.cobertura.chamadasContextualizadas)} de {number(list.cobertura.chamadasElegiveis)} pedidos com projeto e aplicativo identificados</p></div>
      </section>
      <section id="oportunidades" className="mt-10 scroll-mt-6"><p className="text-xs font-semibold uppercase tracking-widest text-maestro-teal">Contextos observados</p><h2 className="mt-1 font-poppins text-2xl font-semibold text-maestro-navy">Oportunidades para avaliar</h2><p className="mt-2 text-sm text-slate-600">Cada item reúne pedidos para o mesmo projeto e aplicativo; nomes reais permanecem ocultos.</p>
        <div className="mt-5 grid gap-4 md:grid-cols-2 xl:grid-cols-3">{opportunities.map((item, index) => <button key={item.contextoId} type="button" aria-pressed={selected === item.contextoId} onClick={() => setSelected(item.contextoId)} className={`rounded-2xl border-2 bg-white p-5 text-left transition-colors hover:bg-[#f3faf7] ${selected === item.contextoId ? 'border-maestro-teal' : 'border-transparent'}`}><span className="rounded-full bg-[#dce9bd] px-3 py-1 text-xs font-semibold text-maestro-navy">Contexto {String(index + 1).padStart(2, '0')}</span><h3 className="mt-5 font-poppins text-lg font-semibold text-maestro-navy">{item.titulo}</h3><p className="mt-2 text-xs text-slate-600">Medido · {item.evidencias.ferramentaPredominante} · {item.evidencias.modeloPredominante}</p><p className="mt-5 border-t border-slate-100 pt-4 text-sm text-maestro-navy"><strong className="text-2xl">{number(item.chamadas)}</strong> pedidos à IA <span className="float-right text-maestro-teal">Ver detalhes →</span></p></button>)}</div>
      </section>
      {selected && <section id="inspecao" className="mt-10 scroll-mt-6"><p className="text-xs font-semibold uppercase tracking-widest text-maestro-teal">Detalhes da oportunidade</p><h2 className="mt-1 font-poppins text-2xl font-semibold text-maestro-navy">Da observação à decisão</h2>{detailLoading && <p role="status" className="mt-5 rounded-2xl bg-white p-8">Carregando evidências…</p>}{detailError && <State icon={<TriangleAlert />} title="Não conseguimos carregar os detalhes" description="Tente novamente para consultar esta oportunidade." retry={() => setDetailAttempt(value => value + 1)} />}{detail && <Inspection detail={detail} />}</section>}
    </>}
  </>;
}

function Inspection({ detail }: { detail: RecurrenceDetail }) {
  const item = detail.oportunidade;
  return <div className="mt-5 rounded-2xl bg-white px-6">
    <Step number="01" title="O que foi observado"><p>{number(item.chamadas)} pedidos à IA concluídos dentro das regras para o mesmo projeto e aplicativo no mês analisado.</p><p>Os registros mostram a frequência de uso. A equipe precisa confirmar se os pedidos eram para a mesma tarefa.</p></Step>
    <Step number="02" title="Evidências medidas"><div className="grid gap-3 sm:grid-cols-2"><Fact label="Pedidos para o mesmo projeto e aplicativo" value={item.chamadas} /><Fact label="Registros consolidados" value={item.evidencias.registrosConsolidados} /><Fact label="Tokens de entrada médios por chamada" value={item.evidencias.tokensEntradaMediosPorChamada} /><Fact label="Tokens de saída médios por chamada" value={item.evidencias.tokensSaidaMediosPorChamada} /></div><p>Ferramenta predominante: <strong>{item.evidencias.ferramentaPredominante}</strong> · Modelo predominante: <strong>{item.evidencias.modeloPredominante}</strong>.</p><p>Departamentos envolvidos: {item.evidencias.departamentos}. {item.evidencias.pessoas.estado === 'DISPONIVEL' ? `${number(item.evidencias.pessoas.quantidade ?? 0)} pessoas distintas.` : 'Quantidade de pessoas suprimida para proteger grupos pequenos.'}</p><p>{item.justificativa}</p></Step>
    <Step number="03" title="Por que avaliar"><p>O grupo atingiu o mínimo de {detail.minimoChamadas} pedidos no mês. Vale conferir se há uma necessidade comum da equipe.</p></Step>
    <Step number="04" title="Limites da análise"><ul className="list-disc pl-5">{item.limitacoes.map(limit => <li key={limit}>{limit}</li>)}</ul><p className="text-xs text-slate-500">Fonte: registros de uso de IA · Regra: {detail.versaoRegra}</p></Step>
    <Step number="05" title="Próximo passo e custo estimado"><p>{item.proposta.acao}</p><p>{item.custoEstimado.estadoEconomico === 'DISPONIVEL' ? `Estimado · custo do período: US$ ${item.custoEstimado.valorUsd?.toLocaleString('pt-BR', { minimumFractionDigits: 2 })}. Não representa economia nem produtividade realizada.` : 'Estimativa indisponível: faltam preços ou tokens completos no catálogo; nenhum valor ausente foi substituído por zero.'}</p></Step>
  </div>;
}

function Step({ number: step, title, children }: { number: string; title: string; children: ReactNode }) { return <div className="grid gap-3 border-b border-slate-100 py-6 last:border-0 sm:grid-cols-[220px_1fr]"><h3 className="flex items-start gap-3 font-semibold text-maestro-navy"><span aria-hidden="true" className="rounded-md bg-[#003b37] px-2 py-1 text-xs text-white">{step}</span>{title}</h3><div className="space-y-2 text-sm leading-6 text-slate-700">{children}</div></div>; }
function Fact({ label, value }: { label: string; value: number }) { return <div className="rounded-xl bg-[#f2f2f1] p-4"><p className="text-xs text-slate-600">{label}</p><strong className="mt-2 block font-poppins text-xl text-maestro-navy">{number(value)}</strong></div>; }
function State({ icon, title, description, retry }: { icon: ReactNode; title: string; description: string; retry?: () => void }) { return <section className="mt-6 flex min-h-[320px] flex-col items-center justify-center rounded-2xl bg-white p-8 text-center"><span className="rounded-full bg-[#dce9bd] p-5 text-maestro-teal">{icon}</span><h2 className="mt-5 font-poppins text-xl font-semibold text-maestro-navy">{title}</h2><p className="mt-2 max-w-lg text-sm leading-6 text-slate-600">{description}</p>{retry && <button type="button" onClick={retry} className="mt-6 inline-flex items-center gap-2 rounded-lg bg-maestro-teal px-4 py-2 text-sm font-semibold text-white"><RotateCcw size={16} /> Tentar novamente</button>}</section>; }
