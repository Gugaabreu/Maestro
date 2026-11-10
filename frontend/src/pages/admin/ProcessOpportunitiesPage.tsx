import { useEffect, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { ApiError } from '../../services/api';
import { getProcessDiagnostic, type ProcessDiagnostic, type ProcessState } from '../../services/processOpportunities';
import { useAuthStore } from '../../store/authStore';

const titles: Record<ProcessState, string> = {
  REPETICAO_PREDOMINANTE: 'Repetição predominante',
  REPETICAO_PARCIAL_COM_EXCECOES: 'Repetição parcial com exceções',
  REPETICAO_PARCIAL: 'Repetição parcial',
  DUPLA_CONFERENCIA_OBSERVADA: 'Dupla conferência observada',
  ROTA_EXCEPCIONAL_OBSERVADA: 'Rota excepcional observada',
  SEM_PADRAO_OBSERVADO: 'Nenhum padrão de repetição observado',
  AMOSTRA_INSUFICIENTE: 'Amostra insuficiente',
  DADOS_INCOMPLETOS: 'Evidência de sequência insuficiente',
  INDISPONIVEL: 'Diagnóstico indisponível',
};

export function ProcessOpportunitiesPage() {
  const user = useAuthStore((state) => state.user);
  if (!user) return null;

  return <AppShell user={user}>
    <main className="mx-auto max-w-[1120px] pb-10">
      <h1 className="font-poppins text-2xl font-semibold text-maestro-navy">Oportunidades de processo</h1>
      <p className="mt-1 text-sm text-slate-600">Examine as evidências e decida se vale avaliar uma proposta de melhoria.</p>
      <ProcessOpportunity key={user.id + ':' + user.company?.id} />
    </main>
  </AppShell>;
}

function ProcessOpportunity() {
  const [diagnostic, setDiagnostic] = useState<ProcessDiagnostic | 'erro' | null>();
  const [showProposal, setShowProposal] = useState(false);
  const [decision, setDecision] = useState<'avaliar' | 'rejeitar' | null>(null);
  useEffect(() => {
    const request = new AbortController();
    getProcessDiagnostic(request.signal)
      .then(data => { if (!request.signal.aborted) setDiagnostic(data); })
      .catch((error) => {
        if (!request.signal.aborted) setDiagnostic(error instanceof ApiError && error.status === 404 ? null : 'erro');
      });
    return () => request.abort();
  }, []);

  if (diagnostic === undefined) return <p role="status" className="mt-6 text-sm">Carregando diagnóstico…</p>;
  if (diagnostic === 'erro') {
    return <p role="alert" className="mt-6 text-sm">Não foi possível carregar o diagnóstico. Tente novamente.</p>;
  }
  if (!diagnostic?.fonte || !diagnostic.evidencias) {
    return <p role="status" className="mt-6 text-sm">Diagnóstico indisponível para esta empresa.</p>;
  }
  const { fonte, evidencias, proposta } = diagnostic;
  return <article className="mt-6 rounded-2xl bg-white p-6 shadow-sm">
    <p className="text-xs font-semibold uppercase text-maestro-teal">Demonstração com dados sintéticos</p>
    <h2 className="mt-2 font-poppins text-lg font-semibold text-maestro-navy">{diagnostic.processo}</h2>
    <p className="mt-1 font-medium text-slate-700">{titles[diagnostic.estado]}</p>
    <nav aria-label="Detalhes do diagnóstico" className="my-4 flex flex-wrap gap-3 border-b border-slate-200 pb-3">
      <button type="button" aria-pressed={!showProposal} onClick={() => setShowProposal(false)}
        className="rounded-lg border px-3 py-2 text-sm aria-pressed:bg-slate-100">Evidências</button>
      <button type="button" aria-pressed={showProposal} onClick={() => setShowProposal(true)}
        className="rounded-lg border px-3 py-2 text-sm aria-pressed:bg-slate-100">Ação proposta</button>
    </nav>
    {showProposal ? <section aria-label="Ação proposta" className="space-y-3 text-sm text-slate-700">
      {proposta ? <>
        <h3 className="font-semibold text-maestro-navy">{proposta.acao}</h3>
        <p>{proposta.hipotese}</p>
        <dl className="space-y-2">
          <div><dt className="font-semibold">Experimento</dt><dd>{proposta.experimento}</dd></div>
          <div><dt className="font-semibold">Métrica de avaliação</dt><dd>{proposta.metrica}</dd></div>
          <div><dt className="font-semibold">Restrição</dt><dd>{proposta.restricao}</dd></div>
        </dl>
        <div className="flex flex-wrap gap-3">
          <button type="button" aria-pressed={decision === 'avaliar'} onClick={() => setDecision('avaliar')}
            className="rounded-lg bg-maestro-teal px-4 py-2 font-semibold text-white">Marcar para avaliação</button>
          <button type="button" aria-pressed={decision === 'rejeitar'} onClick={() => setDecision('rejeitar')}
            className="rounded-lg border px-4 py-2 font-semibold">Rejeitar proposta</button>
        </div>
        {decision && <p role="status">{decision === 'avaliar' ? 'Marcada para avaliação nesta sessão.' : 'Proposta rejeitada nesta sessão.'}</p>}
      </> : <p>{diagnostic.estado === 'DUPLA_CONFERENCIA_OBSERVADA'
        ? 'Preserve as conferências por papéis distintos até revisar a finalidade desse controle.'
        : 'Nenhum experimento proposto para a evidência disponível.'}</p>}
    </section> : <Evidence evidence={evidencias} minimum={fonte.minimoCasos} />}
    <footer className="mt-5 border-t pt-3 text-xs text-slate-600">
      SUI-378 v{fonte.versao} · Regras {fonte.versaoRegras}. A análise descreve padrões observados. Economia e produtividade exigem medição própria.
    </footer>
  </article>;
}

function Evidence({ evidence, minimum }: { evidence: NonNullable<ProcessDiagnostic['evidencias']>; minimum: number }) {
  const { casos, casosComSequenciaValida: denominator } = evidence;
  return <section aria-label="Evidências" className="space-y-3 text-sm text-slate-700">
    <ul className="grid gap-2 sm:grid-cols-2">
      <li>Sequência válida em <strong>{denominator} de {casos}</strong> casos</li>
      <li>Duração completa em <strong>{evidence.casosComDuracaoValida} de {casos}</strong> casos</li>
      <li>Eventos incompletos <strong>{evidence.eventosIncompletos}</strong></li>
    </ul>
    {evidence.casosComRepeticao === null ?
      <p>São necessários pelo menos {minimum} casos válidos para classificar a sequência.</p> : <>
        <dl className="grid gap-2 sm:grid-cols-3">
          <div><dt>Repetição pelo mesmo papel</dt><dd>{evidence.casosComRepeticao} de {denominator}</dd></div>
          <div><dt>Rota excepcional</dt><dd>{evidence.casosComRotaExcepcional} de {denominator}</dd></div>
          <div><dt>Conferência por papéis distintos</dt><dd>{evidence.casosComDuplaConferencia} de {denominator}</dd></div>
        </dl>
        {evidence.atividadeRecorrente && <p>Atividade recorrente mais frequente <strong>{evidence.atividadeRecorrente}</strong></p>}
        <h3 className="font-semibold text-maestro-navy">Variantes observadas</h3>
        <ul className="space-y-2">{evidence.variantes.map(({ casos: count, etapas }) => {
          const sequence = etapas.map(etapa => etapa.atividade + ' (' + etapa.papel + ')').join(' → ');
          return <li key={sequence} className="rounded-lg border border-slate-200 p-3">
            <strong>{count} de {denominator} casos</strong><p className="mt-1">{sequence}</p>
          </li>;
        })}</ul>
      </>}
  </section>;
}
