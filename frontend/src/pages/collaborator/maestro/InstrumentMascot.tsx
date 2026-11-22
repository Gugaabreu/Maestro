import { useEffect, useRef, useState, type PointerEvent } from 'react';
import type { InstrumentId } from './instruments';

const TOUCH_AWAKE_MS = 2000;

/** Quadros de cada mascote, já alinhados (escala e posição) e recortados no mesmo enquadramento. */
const frames: Record<InstrumentId, { file: string; width: number; height: number }> = {
  BL: { file: 'flauta', width: 560, height: 473 },
  EL: { file: 'harpa', width: 560, height: 476 },
  BR: { file: 'violino', width: 560, height: 535 },
  ER: { file: 'violoncelo', width: 560, height: 540 },
};

function src(id: InstrumentId, state: 'fechado' | 'aberto') {
  return `/maestro/${frames[id].file}-${state}.webp`;
}

/**
 * Mascote do instrumento no palco: toca de olhos fechados e abre os olhos quando
 * o ponteiro passa por ele (ou por 2 s após um toque, em telas sem hover).
 *
 * A troca usa um crossfade em duas etapas e um pequeno "susto" ancorado nos pés,
 * para a mudança de pose parecer movimento, e não troca de imagem. É decorativo:
 * o perfil já está escrito no título.
 */
export function InstrumentMascot({ id }: { id: InstrumentId }) {
  const [awake, setAwake] = useState(false);
  const timer = useRef<number | undefined>(undefined);
  const { width, height } = frames[id];

  useEffect(() => () => window.clearTimeout(timer.current), []);

  function wake(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType === 'mouse') return setAwake(true);
    // Toque não tem hover: acorda por um instante e volta a tocar.
    window.clearTimeout(timer.current);
    setAwake(true);
    timer.current = window.setTimeout(() => setAwake(false), TOUCH_AWAKE_MS);
  }

  return <div className="stage-mascot" data-awake={awake} data-instrument={id} style={{ aspectRatio: `${width} / ${height}` }}
    onPointerEnter={wake} onPointerDown={wake}
    onPointerLeave={(event) => { if (event.pointerType === 'mouse') setAwake(false); }}>
    <div className="stage-mascot-idle">
      <div className="stage-mascot-react">
        <img src={src(id, 'fechado')} alt="" width={width} height={height} decoding="async" draggable={false}
          className="stage-mascot-frame is-closed" />
        <img src={src(id, 'aberto')} alt="" width={width} height={height} decoding="async" draggable={false}
          className="stage-mascot-frame is-open" />
      </div>
    </div>
  </div>;
}

/** Versão parada e pequena, para as listas de instrumentos. */
export function InstrumentMascotThumb({ id, className = '' }: { id: InstrumentId; className?: string }) {
  const { width, height } = frames[id];
  return <img src={src(id, 'fechado')} alt="" width={width} height={height} loading="lazy" decoding="async"
    draggable={false} className={`object-contain ${className}`} />;
}
