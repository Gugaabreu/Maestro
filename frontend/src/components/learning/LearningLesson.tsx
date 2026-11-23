import { ArrowLeft, ArrowRight, X } from 'lucide-react';
import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import {
  avaliarUtilidade, dispensarOferta, registrarPasso, submeterDesafio,
  type AvaliacaoDesafio, type LicaoAprendizado, type PassoLicao,
} from '../../services/aprendizado';

const passos = [
  { id: 'TEORIA', nome: 'Teoria', campo: 'teoria' },
  { id: 'CONCEITO', nome: 'Conceito', campo: 'conceito' },
  { id: 'PRATICA', nome: 'Prática', campo: 'pratica' },
  { id: 'DESAFIO', nome: 'Desafio', campo: 'enunciadoDesafio' },
] as const;

const botao = 'inline-flex min-h-11 items-center justify-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-maestro-navy disabled:opacity-60';
const primario = botao + ' bg-[#003b37] text-white hover:bg-maestro-teal';
const secundario = botao + ' border border-slate-300 bg-white text-maestro-navy hover:bg-slate-100';

interface LearningLessonProps {
  licao: LicaoAprendizado;
  aoVoltar: (dispensou?: boolean) => void;
  aoConcluir?: () => void;
  tituloDoDialogo?: string;
  aoMudarOcupacao?: (ocupado: boolean) => void;
}

export function LearningLesson({ licao, aoVoltar, aoConcluir, tituloDoDialogo, aoMudarOcupacao }: LearningLessonProps) {
  const id = useId();
  const titulo = tituloDoDialogo ?? id;
  const VoltarIcone = tituloDoDialogo ? X : ArrowLeft;
  const [vistos, setVistos] = useState<PassoLicao[]>(licao.passosVistos);
  const [indice, setIndice] = useState(() => passos.reduce((ultimo, passo, posicao) =>
    licao.passosVistos.includes(passo.id) ? posicao + 1 : ultimo, 1));
  const [concluida, setConcluida] = useState(licao.estado === 'CONCLUIDA');
  const [texto, setTexto] = useState('');
  const [avaliacao, setAvaliacao] = useState<AvaliacaoDesafio>();
  const [tentativas, setTentativas] = useState(licao.tentativasRestantes);
  const [nota, setNota] = useState<number>();
  const [notaSalva, setNotaSalva] = useState<number>();
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState('');
  const tituloPasso = useRef<HTMLHeadingElement>(null);
  const operacao = useRef<AbortController | null>(null);
  const chaveTentativa = useRef<string | null>(null);
  const passo = passos[indice - 1];

  useEffect(() => { tituloPasso.current?.focus(); }, [indice]);
  useEffect(() => () => operacao.current?.abort(), []);

  async function executar(falha: string, acao: (signal: AbortSignal) => Promise<void>) {
    if (operacao.current) return;
    const controller = new AbortController();
    operacao.current = controller;
    setErro('');
    setOcupado(true);
    aoMudarOcupacao?.(true);
    try {
      await acao(controller.signal);
    } catch {
      if (!controller.signal.aborted) setErro(falha);
    } finally {
      operacao.current = null;
      if (!controller.signal.aborted) {
        setOcupado(false);
        aoMudarOcupacao?.(false);
      }
    }
  }

  function mudarPasso(destino: number) {
    const proximo = passos[destino - 1];
    if (!proximo) return;
    if (vistos.includes(proximo.id)) {
      setErro('');
      setIndice(destino);
      return;
    }
    void executar('Não foi possível registrar o progresso. Tente novamente.', async (signal) => {
      await registrarPasso(licao.ofertaId, proximo.id, signal);
      signal.throwIfAborted();
      setVistos(anteriores => [...anteriores, proximo.id]);
      setIndice(destino);
    });
  }

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    if (!texto.trim() || tentativas === 0) return;
    chaveTentativa.current ??= crypto.randomUUID();
    const chave = chaveTentativa.current;
    void executar('Não foi possível confirmar o envio. Tente novamente para recuperar a mesma tentativa.', async (signal) => {
      const resultado = await submeterDesafio(licao.ofertaId, texto, chave, signal);
      signal.throwIfAborted();
      setAvaliacao(resultado);
      setTentativas(resultado.tentativasRestantes);
      if (!concluida && passos.every(item => vistos.includes(item.id))) {
        setConcluida(true);
        aoConcluir?.();
      }
      setTexto('');
      chaveTentativa.current = null;
    });
  }

  function salvarNota(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    if (nota === undefined) return;
    void executar('Não foi possível salvar a nota. Tente novamente.', async (signal) => {
      await avaliarUtilidade(licao.ofertaId, nota, signal);
      signal.throwIfAborted();
      setNotaSalva(nota);
    });
  }

  function dispensar() {
    void executar('Não foi possível dispensar a lição. Tente novamente.', async (signal) => {
      await dispensarOferta(licao.ofertaId, signal);
      signal.throwIfAborted();
      aoVoltar(true);
    });
  }

  return (
    <article className="rounded-2xl bg-white p-5 text-maestro-navy shadow-sm sm:p-8" aria-labelledby={titulo}>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h2 id={titulo} className="font-poppins text-2xl font-semibold">{licao.titulo}</h2>
          <p className="mt-1 text-sm text-slate-600">
            {licao.origem === 'CURADA' ? 'Conteúdo curado' : 'Variante gerada previamente'}
            {' · '}{Math.max(1, Math.round(licao.duracaoAlvoSegundos / 60))} min
          </p>
        </div>
        <button type="button" className={secundario} disabled={ocupado} onClick={() => aoVoltar()}>
          <VoltarIcone size={16} aria-hidden="true" /> {tituloDoDialogo ? 'Fechar lição' : 'Voltar às lições'}
        </button>
      </div>

      <ol aria-label="Etapas da lição" className="my-5 grid grid-cols-2 gap-2 sm:grid-cols-4">
        {passos.map((item, posicao) => (
          <li key={item.id} aria-current={item.id === passo.id ? 'step' : undefined}
            className={'rounded-lg px-3 py-2 text-sm font-medium ' + (item.id === passo.id ? 'bg-[#003b37] text-white' : 'bg-slate-100 text-slate-700')}>
            {posicao + 1}. {item.nome}
          </li>
        ))}
      </ol>

      <section aria-labelledby="passo-atual" className="rounded-xl border border-slate-200 bg-slate-50 p-4 sm:p-5">
        <h3 id="passo-atual" ref={tituloPasso} tabIndex={-1} className="text-lg font-semibold">{passo.nome}</h3>
        <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-700">{licao[passo.campo]}</p>
        {passo.id === 'TEORIA' && licao.trechoPoliticaEmpresa && (
          <blockquote className="mt-4 border-l-4 border-maestro-teal bg-white p-3 text-sm leading-6 text-slate-700">
            {licao.trechoPoliticaEmpresa}
          </blockquote>
        )}

        {passo.id === 'DESAFIO' && (
          <div className="mt-4 space-y-4">
            <p className="text-sm text-slate-600">Tentativas restantes: {tentativas}</p>
            {tentativas > 0 && avaliacao?.resultado !== 'APROVADO' && (
              <form onSubmit={enviar} className="space-y-3">
                <label htmlFor="texto-desafio" className="block text-sm font-semibold">Sua resposta</label>
                <textarea id="texto-desafio" aria-describedby="privacidade-desafio" rows={5} required maxLength={50_000}
                  className="w-full rounded-lg border border-slate-300 bg-white p-3 text-sm focus-visible:outline focus-visible:outline-2 focus-visible:outline-maestro-teal"
                  disabled={ocupado} value={texto} onChange={(evento) => {
                    setTexto(evento.target.value);
                    chaveTentativa.current = null;
                  }} />
                <p id="privacidade-desafio" className="text-sm text-slate-600">Use exemplos fictícios. O Maestro guarda apenas o resultado da avaliação.</p>
                <button type="submit" className={primario} disabled={ocupado || !texto.trim()}>
                  {avaliacao ? 'Enviar nova tentativa' : 'Enviar desafio'}
                </button>
              </form>
            )}
            {avaliacao && (
              <div role="status" className="space-y-2 rounded-lg border border-slate-200 bg-white p-4 text-sm">
                <h4 className="font-semibold">{avaliacao.resultado === 'APROVADO' ? 'Desafio aprovado' : 'Desafio ainda não aprovado'}</h4>
                {avaliacao.criteriosAtendidos.length > 0 && <p>Critérios atendidos: {avaliacao.criteriosAtendidos.join(', ')}</p>}
                {avaliacao.criteriosNaoAtendidos.length > 0 && <p>Critérios a melhorar: {avaliacao.criteriosNaoAtendidos.join(', ')}</p>}
                {avaliacao.feedback.length > 0 && <ul className="list-disc pl-5">{avaliacao.feedback.map((item, posicao) => <li key={posicao}>{item}</li>)}</ul>}
              </div>
            )}
          </div>
        )}
      </section>

      {erro && <p role="alert" className="mt-4 rounded-lg bg-rose-50 p-3 text-sm text-rose-800">{erro}</p>}

      <div className="mt-4 flex flex-wrap gap-3">
        {indice > 1 && <button className={secundario} type="button" disabled={ocupado} onClick={() => mudarPasso(indice - 1)}><ArrowLeft size={16} aria-hidden="true" /> Etapa anterior</button>}
        {indice < passos.length && <button className={primario} type="button" disabled={ocupado} onClick={() => mudarPasso(indice + 1)}>Próxima etapa <ArrowRight size={16} aria-hidden="true" /></button>}
        {!concluida && <button className={secundario} type="button" disabled={ocupado} onClick={dispensar}>Dispensar lição</button>}
      </div>

      {concluida && passo.id === 'DESAFIO' && (
        <form onSubmit={salvarNota} className="mt-5 rounded-xl border border-slate-200 p-4">
          <label htmlFor="utilidade-licao" className="block text-sm font-semibold">Qual foi a utilidade desta lição?</label>
          <div className="mt-2 flex flex-wrap gap-3">
            <select id="utilidade-licao" className="min-h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm"
              disabled={ocupado || notaSalva !== undefined} value={nota ?? ''} onChange={evento => setNota(Number(evento.target.value) || undefined)}>
              <option value="">Selecione uma nota</option>
              <option value="1">1 — Pouco útil</option>
              <option value="2">2</option>
              <option value="3">3</option>
              <option value="4">4</option>
              <option value="5">5 — Muito útil</option>
            </select>
            <button type="submit" className={primario} disabled={ocupado || nota === undefined || notaSalva !== undefined}>Salvar nota</button>
          </div>
          {notaSalva !== undefined && <p role="status" className="mt-2 text-sm text-maestro-teal">Nota registrada.</p>}
        </form>
      )}
    </article>
  );
}
