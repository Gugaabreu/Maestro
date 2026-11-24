import { ArrowLeft, ArrowRight, BookOpen, Clock3 } from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { AppShell } from '../layout/AppShell';
import { abrirOferta } from './abrirOferta';
import { LearningLesson } from './LearningLesson';
import { ApiError } from '../../services/api';
import { efetivarOfertasContextuais, listarOfertas, pedirLicao, type ContextoAprendizado, type LicaoAprendizado, type OfertasAprendizado } from '../../services/aprendizado';
import { useAuthStore } from '../../store/authStore';
import { LearningEfficacyCatalog } from './LearningEfficacyCatalog';

const actionClass = 'inline-flex min-h-11 items-center justify-center gap-2 rounded-lg bg-[#003b37] px-4 py-2 text-sm font-semibold text-white hover:bg-maestro-teal focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-maestro-navy disabled:opacity-60';
const lessonCardClass = 'flex flex-col items-start gap-3 rounded-xl border border-slate-200 p-3';

type LearningCatalogProps = { contexto: ContextoAprendizado; returnTo: string; title: string; description: string };

export function periodoAdministrativo(agora = new Date()) {
  const partes = new Intl.DateTimeFormat('en-US', {
    timeZone: 'America/Sao_Paulo', year: 'numeric', month: 'numeric',
  }).formatToParts(agora);
  const ano = Number(partes.find(parte => parte.type === 'year')?.value);
  const mes = Number(partes.find(parte => parte.type === 'month')?.value) - 1;
  const fim = new Date(Date.UTC(ano, mes, 1));
  const inicio = new Date(Date.UTC(fim.getUTCFullYear(), fim.getUTCMonth() - 3, 1));
  return { inicio: inicio.toISOString().slice(0, 10), fim: fim.toISOString().slice(0, 10) };
}

export function LearningCatalog({ contexto, returnTo, title, description }: LearningCatalogProps) {
  const user = useAuthStore(state => state.user);
  const [search, setSearch] = useSearchParams();
  const context = useMemo<ContextoAprendizado>(() => contexto, [contexto]);
  const periodoAdmin = useMemo(periodoAdministrativo, []);
  const [lista, setLista] = useState<OfertasAprendizado>();
  const [licao, setLicao] = useState<LicaoAprendizado>();
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState('');
  const [aviso, setAviso] = useState('');
  const titulo = useRef<HTMLHeadingElement>(null);
  const requisicao = useRef<AbortController | null>(null);
  const deepLinkHandled = useRef(false);

  const carregar = useCallback(async (contextual: boolean) => {
    requisicao.current?.abort();
    const controller = new AbortController();
    requisicao.current = controller;
    setOcupado(true); setErro('');
    try {
      const dados = await (contextual ? efetivarOfertasContextuais(context, controller.signal) : listarOfertas(controller.signal));
      if (!controller.signal.aborted) setLista(dados);
    } catch {
      if (!controller.signal.aborted) setErro('Não foi possível carregar as lições.');
    } finally {
      if (!controller.signal.aborted) setOcupado(false);
    }
  }, [context]);

  useEffect(() => { titulo.current?.focus(); void carregar(true); return () => requisicao.current?.abort(); }, [carregar]);

  useEffect(() => {
    const codigo = search.get('licao');
    if (!codigo || !lista || deepLinkHandled.current || licao || ocupado) return;
    const disponivel = lista.catalogo.some(item => item.codigoTecnica === codigo);
    if (!disponivel) return;
    deepLinkHandled.current = true;
    const existente = lista.ofertas.find(item => item.codigoTecnica === codigo && item.estado !== 'DISPENSADA');
    void abrirLicao(async signal => existente?.ofertaId ?? (await pedirLicao(codigo, signal)).ofertaId);
    setSearch(previous => { const next = new URLSearchParams(previous); next.delete('licao'); return next; }, { replace: true });
  }, [lista, search, licao, ocupado, setSearch]);

  async function abrirLicao(ofertaId: (signal: AbortSignal) => Promise<string>) {
    requisicao.current?.abort();
    const controller = new AbortController();
    requisicao.current = controller;
    setOcupado(true); setErro(''); setAviso('');
    try {
      const id = await ofertaId(controller.signal);
      controller.signal.throwIfAborted();
      setLicao(await abrirOferta(id, controller.signal));
    } catch (falha) {
      if (!controller.signal.aborted) setErro(falha instanceof ApiError && falha.status === 409
        ? 'Esta lição ainda não está disponível para uma nova tentativa.' : 'Não foi possível abrir a lição. Tente novamente.');
    } finally {
      if (!controller.signal.aborted) setOcupado(false);
    }
  }

  function voltarParaLista(dispensou = false) {
    setLicao(undefined); setAviso(dispensou ? 'Lição dispensada.' : ''); titulo.current?.focus(); void carregar(false);
  }

  if (!user) return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1060px] pb-10">
    <Link to={returnTo} className="inline-flex min-h-11 items-center gap-2 text-sm font-semibold text-maestro-teal focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2"><ArrowLeft size={18} aria-hidden="true" /> Voltar ao painel</Link>
    <header className="mb-6 mt-2 rounded-2xl bg-[#003b37] px-6 py-7 text-white sm:px-9 sm:py-9"><BookOpen size={24} className="text-[#dce9bd]" aria-hidden="true" /><h1 ref={titulo} tabIndex={-1} className="mt-3 font-poppins text-3xl font-semibold sm:text-4xl">{title}</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-[#d7e9e5]">{description}</p></header>
    {licao ? <LearningLesson key={licao.ofertaId} licao={licao} aoVoltar={voltarParaLista} /> : <>
      {ocupado && <p role="status" className="mb-4 text-sm text-maestro-navy">{lista ? 'Preparando a lição…' : 'Carregando lições…'}</p>}
      {aviso && <p role="status" className="mb-4 rounded-lg bg-[#dce9bd] p-3 text-sm text-maestro-navy">{aviso}</p>}
      {erro && <div role="alert" className="mb-4 flex flex-wrap items-center gap-3 rounded-xl border border-rose-200 bg-white p-4 text-sm text-rose-800"><span>{erro}</span>{!lista && <button type="button" className={actionClass} disabled={ocupado} onClick={() => void carregar(true)}>Tentar novamente</button>}</div>}
      {lista && <div className="grid gap-5 md:grid-cols-2">
        <section aria-labelledby="minhas-licoes" className="rounded-2xl bg-white p-5 shadow-sm sm:p-6"><h2 id="minhas-licoes" className="font-poppins text-xl font-semibold text-maestro-navy">Minhas lições</h2>
          {lista.ofertas.length ? <ul className="mt-4 space-y-3">{lista.ofertas.map(oferta => <li key={oferta.ofertaId} className={lessonCardClass}><div className="min-w-0 w-full"><p className="font-semibold text-maestro-navy">{oferta.titulo}</p>{oferta.estado === 'CONCLUIDA' && <p className="mt-1 text-xs text-slate-600">Concluída</p>}</div><button type="button" className={actionClass} aria-label={(oferta.estado === 'OFERECIDA' ? 'Abrir lição' : oferta.estado === 'INICIADA' ? 'Continuar' : 'Ver lição') + ': ' + oferta.titulo} disabled={ocupado} onClick={() => void abrirLicao(async () => oferta.ofertaId)}>{oferta.estado === 'OFERECIDA' ? 'Abrir lição' : oferta.estado === 'INICIADA' ? 'Continuar' : 'Ver lição'} <ArrowRight size={16} aria-hidden="true" /></button></li>)}</ul> : <p className="mt-2 text-sm leading-6 text-slate-600">Nenhuma lição em andamento.</p>}
        </section>
        <section aria-labelledby="catalogo-licoes" className="rounded-2xl bg-white p-5 shadow-sm sm:p-6"><h2 id="catalogo-licoes" className="font-poppins text-xl font-semibold text-maestro-navy">Lições por pedido</h2>
          {lista.catalogo.length ? <ul className="mt-4 space-y-3">{lista.catalogo.map(item => <li key={item.codigoTecnica} className={lessonCardClass}><p className="min-w-0 w-full font-semibold text-maestro-navy">{item.titulo}</p><button type="button" className={actionClass} aria-label={'Pedir lição: ' + item.titulo} disabled={ocupado} onClick={() => void abrirLicao(async signal => (await pedirLicao(item.codigoTecnica, signal)).ofertaId)}>Pedir lição <ArrowRight size={16} aria-hidden="true" /></button></li>)}</ul> : <p className="mt-2 flex gap-2 text-sm leading-6 text-slate-600"><Clock3 className="mt-1 shrink-0" size={16} aria-hidden="true" /> Nenhuma lição publicada para seu perfil agora.</p>}
        </section>
      </div>}
      {lista && context.tela !== 'PAINEL_COLABORADOR' && <LearningEfficacyCatalog
        inicio={context.tela === 'PAINEL_GESTOR' ? context.from : periodoAdmin.inicio}
        fim={context.tela === 'PAINEL_GESTOR' ? context.to : periodoAdmin.fim} />}
    </>}
  </main></AppShell>;
}
