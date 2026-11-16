import { useEffect, useState } from 'react';
import { getRecurrenceOpportunity, listRecurrenceOpportunities, type RecurrenceDetail, type RecurrenceList } from '../../services/recurrenceOpportunities';

const count = new Intl.NumberFormat('pt-BR');

export function RecurrenceOpportunitiesPanel() {
  const [opened, setOpened] = useState(false);
  const currentMonth = new Date().toISOString().slice(0, 7);
  const [month, setMonth] = useState(currentMonth);

  return (
    <section aria-labelledby="recurrence-heading" className="mb-8 rounded-2xl border border-slate-200 bg-white p-5 sm:p-6">
      <h2 id="recurrence-heading" className="font-poppins text-xl font-semibold text-maestro-navy">Uso frequente de IA</h2>
      <p className="mt-2 text-sm leading-6 text-slate-600">
        Veja onde a IA é usada com frequência e descubra o que vale revisar com a equipe.
      </p>
      {!opened ? (
        <button type="button" onClick={() => setOpened(true)} className="mt-4 rounded-lg border border-maestro-teal px-4 py-2 text-sm font-semibold text-maestro-teal">
          Ver usos frequentes
        </button>
      ) : (
        <>
          <label className="mt-4 block w-fit text-xs font-medium text-slate-600">
            Mês analisado
            <input type="month" required min="0001-01" max={currentMonth} value={month}
              onChange={(event) => setMonth(event.target.value)}
              className="mt-1 block min-h-10 rounded-lg border border-slate-300 bg-white px-3 text-sm text-maestro-navy" />
          </label>
          {month && month >= '0001-01' && month <= currentMonth
            ? <MonthlyOpportunities key={month} month={month} />
            : <p className="mt-4 text-sm text-slate-600">Selecione um mês até o mês atual.</p>}
        </>
      )}
    </section>
  );
}

function MonthlyOpportunities({ month }: { month: string }) {
  const [result, setResult] = useState<RecurrenceList | 'error'>();
  const [attempt, setAttempt] = useState(0);
  const [selected, setSelected] = useState<string>();

  useEffect(() => {
    const controller = new AbortController();
    listRecurrenceOpportunities(month, controller.signal)
      .then((value) => { if (!controller.signal.aborted) setResult(value); })
      .catch(() => { if (!controller.signal.aborted) setResult('error'); });
    return () => controller.abort();
  }, [month, attempt]);

  if (result === undefined) return <p role="status" className="mt-4 text-sm text-slate-600">Consultando o histórico…</p>;
  if (result === 'error') return (
    <div className="mt-4 text-sm">
      <p role="alert" className="text-rose-700">Não foi possível consultar o histórico de uso de IA.</p>
      <button type="button" className="mt-2 font-semibold text-maestro-teal underline" onClick={() => {
        setResult(undefined);
        setAttempt((value) => value + 1);
      }}>Tentar novamente</button>
    </div>
  );

  const { cobertura, minimoChamadas, estado, oportunidades } = result;
  return (
    <div className="mt-4 text-sm text-slate-700">
      <p><strong>{count.format(cobertura.chamadasContextualizadas)} de {count.format(cobertura.chamadasElegiveis)}</strong> pedidos à IA concluídos dentro das regras têm projeto e aplicativo identificados.</p>
      {estado === 'DADOS_INSUFICIENTES' && (
        <p className="mt-2">Há poucos dados para avaliar este mês. Confira se o projeto e o aplicativo foram registrados ou consulte outro mês. A análise começa com {minimoChamadas} pedidos para o mesmo projeto e aplicativo.</p>
      )}
      {estado === 'NENHUMA_OPORTUNIDADE' && (
        <p className="mt-2">Neste mês, nenhum projeto e aplicativo chegou a {minimoChamadas} pedidos à IA.</p>
      )}
      {oportunidades.length > 0 && (
        <ul className="mt-4 space-y-2">
          {oportunidades.map(({ contextoId, titulo, chamadas }) => (
            <li key={contextoId} className="rounded-xl border border-slate-200">
              <button type="button" aria-expanded={selected === contextoId} onClick={() => setSelected(selected === contextoId ? undefined : contextoId)}
                className="flex w-full flex-wrap items-center justify-between gap-2 px-4 py-3 text-left font-semibold text-maestro-navy">
                <span>{titulo} <span className="ml-1 text-xs font-normal text-slate-500">Ref. {contextoId.slice(0, 10)}</span></span>
                <span>{count.format(chamadas)} pedidos à IA</span>
              </button>
              {selected === contextoId && <OpportunityDetail month={month} contextId={contextoId} />}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function OpportunityDetail({ month, contextId }: { month: string; contextId: string }) {
  const [result, setResult] = useState<RecurrenceDetail | 'error'>();
  useEffect(() => {
    const controller = new AbortController();
    getRecurrenceOpportunity(month, contextId, controller.signal)
      .then((value) => { if (!controller.signal.aborted) setResult(value); })
      .catch(() => { if (!controller.signal.aborted) setResult('error'); });
    return () => controller.abort();
  }, [month, contextId]);

  if (result === undefined) return <p role="status" className="px-4 pb-4">Carregando detalhes…</p>;
  if (result === 'error') return <p role="alert" className="px-4 pb-4 text-rose-700">Não foi possível abrir os detalhes. Feche e abra novamente para tentar de novo.</p>;

  const { evidencias, justificativa, proposta, limitacoes } = result.oportunidade;
  return (
    <div className="space-y-2 border-t border-slate-100 bg-slate-50 px-4 py-4 leading-6">
      <p>{justificativa} A contagem vem de <strong>{count.format(evidencias.registrosConsolidados)} registros do histórico</strong>.</p>
      <h3 className="font-semibold text-maestro-navy">O que conversar com a equipe</h3>
      <p>{proposta.acao}</p>
      <ul className="list-disc space-y-1 pl-5 text-slate-600">
        {limitacoes.map((limitation) => <li key={limitation}>{limitation}</li>)}
      </ul>
    </div>
  );
}
