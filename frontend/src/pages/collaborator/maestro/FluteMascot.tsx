import { useEffect, useRef, useState, type PointerEvent } from 'react';

const TOUCH_AWAKE_MS = 2000;

/**
 * Mascote da Flauta: toca de olhos fechados e abre os olhos quando o ponteiro
 * passa por ele (ou por 2 s após um toque, em telas sem hover).
 *
 * Os dois quadros vêm alinhados pelos pés. A troca usa um crossfade em duas
 * etapas e um pequeno "susto" ancorado nos pés, para a mudança de pose parecer
 * movimento, e não troca de imagem. É decorativo: o perfil já está no título.
 */
export function FluteMascot() {
  const [awake, setAwake] = useState(false);
  const timer = useRef<number | undefined>(undefined);

  useEffect(() => () => window.clearTimeout(timer.current), []);

  function wake(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType === 'mouse') return setAwake(true);
    // Toque não tem hover: acorda por um instante e volta a tocar.
    window.clearTimeout(timer.current);
    setAwake(true);
    timer.current = window.setTimeout(() => setAwake(false), TOUCH_AWAKE_MS);
  }

  return <div className="flute-mascot" data-awake={awake}
    onPointerEnter={wake} onPointerDown={wake}
    onPointerLeave={(event) => { if (event.pointerType === 'mouse') setAwake(false); }}>
    <div className="flute-mascot-idle">
      <div className="flute-mascot-react">
        <img src="/maestro/flauta-fechado.webp" alt="" width={560} height={473} decoding="async" draggable={false}
          className="flute-mascot-frame is-closed" />
        <img src="/maestro/flauta-aberto.webp" alt="" width={560} height={473} decoding="async" draggable={false}
          className="flute-mascot-frame is-open" />
      </div>
    </div>
  </div>;
}
