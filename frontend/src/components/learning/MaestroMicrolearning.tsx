import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useModalFocus } from '../../hooks/useModalFocus';
import {
  dispensarOferta, efetivarOfertasContextuais, listarOfertas,
  type ContextoAprendizado, type LicaoAprendizado, type OfertaAprendizado,
} from '../../services/aprendizado';
import { abrirOferta } from './abrirOferta';
import { LearningLesson } from './LearningLesson';
import './MaestroMicrolearning.css';

type Consulta = 'carregando' | 'pronta' | 'erroContexto' | 'erroLista';

const foco = 'focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-maestro-navy';

type MaestroMicrolearningProps = ContextoAprendizado & {
  caminhoCatalogo?: string;
  apresentacao?: 'padrao' | 'organica';
};

export function MaestroMicrolearning({ tela, from, to, caminhoCatalogo, apresentacao = 'padrao' }: MaestroMicrolearningProps) {
  const [ofertas, setOfertas] = useState<OfertaAprendizado[]>([]);
  const [consulta, setConsulta] = useState<Consulta>('carregando');
  const [balaoAberto, setBalaoAberto] = useState(false);
  const [licao, setLicao] = useState<LicaoAprendizado>();
  const [ocupado, setOcupado] = useState(false);
  const [erroAcao, setErroAcao] = useState('');
  const botao = useRef<HTMLButtonElement>(null);
  const requisicao = useRef<AbortController | null>(null);
  const operacao = useRef<AbortController | null>(null);
  const balaoId = useId();
  const sinalId = useId();

  const ativas = ofertas.filter(({ estado }) => estado === 'OFERECIDA' || estado === 'INICIADA');

  const carregarOfertas = useCallback(async (contextuais: boolean) => {
    requisicao.current?.abort();
    const controller = new AbortController();
    requisicao.current = controller;
    setConsulta('carregando');
    try {
      const contexto: ContextoAprendizado = tela === 'PAINEL_GESTOR' ? { tela, from, to } : { tela };
      const painel = await (contextuais
        ? efetivarOfertasContextuais(contexto, controller.signal)
        : listarOfertas(controller.signal));
      controller.signal.throwIfAborted();
      setOfertas(painel.ofertas);
      setConsulta('pronta');
    } catch {
      if (controller.signal.aborted) return;
      setOfertas([]);
      setConsulta(contextuais ? 'erroContexto' : 'erroLista');
    }
  }, [tela, from, to]);

  useEffect(() => {
    void carregarOfertas(true);
    return () => requisicao.current?.abort();
  }, [carregarOfertas]);

  useEffect(() => () => {
    operacao.current?.abort();
    operacao.current = null;
  }, []);

  function fecharBalao() {
    setBalaoAberto(false);
    setErroAcao('');
    botao.current?.focus();

    if (operacao.current) {
      operacao.current.abort();
      operacao.current = null;
      setOcupado(false);
      void carregarOfertas(false);
    }
  }

  async function executar(mensagem: string, acao: (signal: AbortSignal) => Promise<void>) {
    if (operacao.current) return;
    const controller = new AbortController();
    operacao.current = controller;
    setErroAcao('');
    setOcupado(true);
    try {
      await acao(controller.signal);
    } catch {
      if (!controller.signal.aborted) setErroAcao(mensagem);
    } finally {
      if (operacao.current === controller) {
        operacao.current = null;
        setOcupado(false);
      }
    }
  }

  function abrir(oferta: OfertaAprendizado) {
    void executar('Não foi possível abrir a lição. Tente novamente.', async (signal) => {
      const detalhe = await abrirOferta(oferta.ofertaId, signal);
      if (detalhe.estado !== 'INICIADA') {
        void carregarOfertas(false);
        throw new Error('Oferta fora da janela de prática');
      }
      setBalaoAberto(false);
      setLicao(detalhe);
    });
  }

  function dispensar(oferta: OfertaAprendizado) {
    void executar('Não foi possível dispensar a lição. Tente novamente.', async (signal) => {
      await dispensarOferta(oferta.ofertaId, signal);
      signal.throwIfAborted();
      setOfertas(anteriores => anteriores.filter(item => item.ofertaId !== oferta.ofertaId));
      setBalaoAberto(false);
      botao.current?.focus();
      void carregarOfertas(false);
    });
  }

  function fecharLicao(dispensou = false) {
    if (dispensou && licao) {
      setOfertas(anteriores => anteriores.filter(item => item.ofertaId !== licao.ofertaId));
    }
    setLicao(undefined);
    botao.current?.focus();
    void carregarOfertas(false);
  }

  return (
    <section aria-label="Aprendizado com o Maestro" className={`flex w-full flex-col gap-2 ${apresentacao === 'organica' ? 'maestro-learning-organic sm:w-fit' : 'sm:w-fit sm:max-w-sm'}`}
      onKeyDown={evento => {
        if (balaoAberto && evento.key === 'Escape') {
          evento.preventDefault();
          evento.stopPropagation();
          fecharBalao();
        }
      }}>
      <button ref={botao} type="button" aria-label="Aprender com o Maestro" aria-expanded={balaoAberto}
        aria-controls={balaoId} aria-describedby={ativas.length ? sinalId : undefined}
        onClick={() => balaoAberto ? fecharBalao() : setBalaoAberto(true)}
        className={`maestro-learning-trigger ${apresentacao === 'organica' ? 'maestro-learning-trigger-organic' : 'inline-flex w-fit items-center gap-3 rounded-xl border border-[#bfd5c6] bg-white py-1 pl-1 pr-3 hover:bg-[#f2f7ee]'} text-left text-maestro-navy ${foco}`}>
        {apresentacao === 'organica' ? <>
          <span className="maestro-learning-speech">
            <span className="text-sm font-semibold">Aprender com o Maestro</span>
            {ativas.length > 0 && <span id={sinalId} className="mt-1 inline-flex w-fit items-center gap-1.5 rounded-full bg-[#dce9bd] px-2 py-0.5 text-xs font-semibold text-[#003b37]">
              <span aria-hidden="true" className="h-1.5 w-1.5 rounded-full bg-maestro-teal" /> Lição disponível
            </span>}
          </span>
          <span className="maestro-learning-mascot" aria-hidden="true">
            <span className="maestro-learning-mascot-idle">
              <img src="/maestro/maestro-decisao.png" alt="" width={168} height={168} className="maestro-learning-frame maestro-learning-frame-rest" />
              <img src="/maestro/maestro-decisao-hover.png" alt="" width={168} height={168} className="maestro-learning-frame maestro-learning-frame-hover" />
            </span>
          </span>
        </> : <>
          <span className="flex h-14 w-14 shrink-0 items-center justify-center rounded-lg bg-[#dce9bd]">
            <img src="/maestro/batuta-microlearning.webp" alt="Batuta, mascote do Maestro" width={48} height={48} className="h-12 w-12 object-contain" />
          </span>
          <span className="flex min-w-0 flex-col gap-1">
            <span className="text-sm font-semibold">Aprender com o Maestro</span>
            {ativas.length > 0 && <span id={sinalId} className="inline-flex w-fit items-center gap-1.5 rounded-full bg-[#dce9bd] px-2 py-0.5 text-xs font-semibold text-[#003b37]">
              <span aria-hidden="true" className="h-1.5 w-1.5 rounded-full bg-maestro-teal" /> Lição disponível
            </span>}
          </span>
        </>}
      </button>

      <div id={balaoId} hidden={!balaoAberto} className="w-full min-w-0 rounded-xl border border-[#bfd5c6] bg-white p-4 text-sm text-maestro-navy shadow-sm">
        {balaoAberto && (
          <>
            {consulta === 'carregando' && <p role="status">Carregando lições…</p>}
            {consulta === 'pronta' && ativas.length === 0 && <p>Nenhuma sugestão para este painel agora.</p>}
            {(consulta === 'erroContexto' || consulta === 'erroLista') && (
              <div className="space-y-2">
                <p role="alert">Não foi possível carregar as lições.</p>
                <button type="button" className={'font-semibold text-maestro-teal underline ' + foco}
                  onClick={() => void carregarOfertas(consulta === 'erroContexto')}>Tentar novamente</button>
              </div>
            )}
            {ativas.length > 0 && (
              <ul aria-label="Sugestões de lições" className="space-y-3">
                {ativas.map(oferta => (
                  <li key={oferta.ofertaId} className="rounded-lg bg-[#f2f7ee] p-3">
                    <p id={balaoId + oferta.ofertaId} className="break-words font-semibold">{oferta.titulo}</p>
                    <div className="mt-2 flex flex-wrap items-center gap-2">
                      <button type="button" className={'min-h-11 rounded-lg bg-[#003b37] px-3 font-semibold text-white hover:bg-maestro-teal disabled:opacity-60 ' + foco}
                        aria-describedby={balaoId + oferta.ofertaId} disabled={ocupado || consulta === 'carregando'} onClick={() => abrir(oferta)}>
                        {oferta.estado === 'INICIADA' ? 'Retomar lição' : 'Entender'}
                      </button>
                      <button type="button" className={'min-h-11 rounded-lg px-3 font-semibold hover:bg-white disabled:opacity-60 ' + foco}
                        aria-describedby={balaoId + oferta.ofertaId} disabled={ocupado || consulta === 'carregando'} onClick={() => dispensar(oferta)}>Agora não</button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
            {erroAcao && <p role="alert" className="mt-2 text-rose-800">{erroAcao}</p>}
            {caminhoCatalogo && (
              <a href={caminhoCatalogo} className={'mt-2 inline-flex min-h-11 items-center rounded-md font-semibold text-maestro-teal underline ' + foco}>
                Ver catálogo e histórico
              </a>
            )}
          </>
        )}
      </div>

      {licao && <ModalLicao licao={licao} aoFechar={fecharLicao} aoConcluir={() => void carregarOfertas(false)} />}
    </section>
  );
}

function ModalLicao({ licao, aoFechar, aoConcluir }: {
  licao: LicaoAprendizado;
  aoFechar: (dispensou?: boolean) => void;
  aoConcluir: () => void;
}) {
  const tituloId = useId();
  const [gravando, setGravando] = useState(false);
  const dialogo = useModalFocus<HTMLDivElement>(() => {
    if (!gravando) aoFechar();
  });

  return createPortal(
    <div className="fixed inset-0 z-50 overflow-y-auto overscroll-contain bg-slate-950/60 p-2 sm:p-6">
      <div ref={dialogo} role="dialog" aria-modal="true" aria-labelledby={tituloId} aria-busy={gravando} tabIndex={-1}
        className="mx-auto my-2 max-w-3xl rounded-2xl bg-white sm:my-6">
        <LearningLesson key={licao.ofertaId} licao={licao} aoVoltar={aoFechar} aoConcluir={aoConcluir}
          tituloDoDialogo={tituloId} aoMudarOcupacao={setGravando} />
      </div>
    </div>,
    document.body,
  );
}

