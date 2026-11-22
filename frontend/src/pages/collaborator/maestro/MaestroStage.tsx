import type { ReactNode } from 'react';
import type { AiUsageInference } from '../../../services/aiProfiles';
import type { HourlyTokens } from '../../../services/collaboratorHourlyTokens';
import type { summarizeTools } from '../CollaboratorProfileCharts';
import { InstrumentMascot, InstrumentMascotThumb } from './InstrumentMascot';
import { axisLabels, instrumentOrder, instruments, neighbours, type Instrument } from './instruments';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });
const percent = new Intl.NumberFormat('pt-BR', { style: 'percent', maximumFractionDigits: 0 });
const shortDate = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: 'short', timeZone: 'UTC' });

type Tools = ReturnType<typeof summarizeTools>;

/** Uso por dia nos últimos 30 dias da janela, a partir dos tokens por hora. */
export function lastThirtyDays(hours: HourlyTokens[] | null, lastDay: string) {
  if (!hours) return null;
  const totals = new Map<string, { tokens: number; used: boolean }>();
  for (const row of hours) {
    const day = totals.get(row.dia) ?? { tokens: 0, used: false };
    day.tokens += row.tokens ?? 0;
    day.used ||= (row.tokens ?? 0) > 0 || row.registrosSemTokens > 0;
    totals.set(row.dia, day);
  }
  const end = new Date(`${lastDay}T00:00:00Z`);
  return Array.from({ length: 30 }, (_, index) => {
    const date = new Date(end);
    date.setUTCDate(end.getUTCDate() - 29 + index);
    const key = date.toISOString().slice(0, 10);
    return { day: key, ...(totals.get(key) ?? { tokens: 0, used: false }) };
  });
}

function Hero({ greeting, title, instrument, children }: {
  greeting: string; title: string; instrument: Instrument | null; children?: ReactNode;
}) {
  return <div className="maestro-hero">
    <div className="min-w-0">
      <p className="maestro-greeting">{greeting}</p>
      <h2 id="profile-summary-heading" className="maestro-title">{title}</h2>
      {children}
    </div>
    {instrument && <figure className="maestro-spotlight" aria-hidden="true">
      <div className="maestro-beam" />
      <InstrumentMascot id={instrument.id} />
      <div className="maestro-floor" />
    </figure>}
  </div>;
}

const decimal = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
// Quatro vezes a fronteira (ou um quarto dela) já fica na ponta da régua.
const AXIS_SPAN = Math.log(4);

/**
 * Posição na régua, em %, com a fronteira no meio. O lado "alto" (E, R) fica à
 * esquerda. A escala é log1p, a mesma em que o pipeline calcula o corte, então
 * o lado mostrado é sempre o lado em que a pessoa foi classificada.
 */
export function axisPosition(value: number, boundary: number) {
  const distance = Math.log1p(value) - Math.log1p(boundary);
  if (distance === 0) return 51;
  const offset = Math.max(4, Math.min(45, Math.abs(distance) / AXIS_SPAN * 45));
  return distance > 0 ? 50 - offset : 50 + offset;
}

function AxisSlider({ left, right, side, detail, value, boundary, distance }: {
  left: string; right: string; side: 'left' | 'right'; detail: string;
  value: number | null; boundary: number | null; distance: string | null;
}) {
  const precise = value != null && boundary != null;
  const position = precise ? axisPosition(value, boundary) : side === 'left' ? 22 : 78;
  const label = `Seu lado: ${side === 'left' ? left : right}.${distance ? ` ${distance}` : ''}`;
  return <div className="maestro-axis">
    <div className="flex justify-between gap-3 text-sm">
      <span className={side === 'left' ? 'font-semibold' : 'maestro-muted'}>{left}</span>
      <span className={side === 'right' ? 'font-semibold' : 'maestro-muted'}>{right}</span>
    </div>
    <div className="maestro-track" role="img" aria-label={label} tabIndex={0} title={detail}>
      {precise && <span className="maestro-boundary" aria-hidden="true" />}
      <span className="maestro-knob" style={{ left: `${position}%` }} />
    </div>
    <div className="maestro-axis-info" aria-live="polite">
      <p className="maestro-muted mt-1 text-xs">{detail}</p>
      {distance && <p className="mt-0.5 text-xs">{distance}</p>}
    </div>
  </div>;
}

function tokensDistance(value: number | null, boundary: number | null | undefined) {
  if (value == null || boundary == null || boundary <= 0) return null;
  const percentage = Math.round(Math.abs(value - boundary) / boundary * 100);
  const where = value > boundary ? 'acima' : 'abaixo';
  return `Fronteira na sua empresa: ${number.format(boundary)} tokens. Você está ${percentage === 0 ? 'praticamente nela' : `${percentage}% ${where}`}.`;
}

function daysDistance(value: number | null, boundary: number | null | undefined) {
  if (value == null || boundary == null) return null;
  const gap = Math.abs(value - boundary);
  const where = value > boundary ? 'acima' : 'abaixo';
  return `Fronteira na sua empresa: ${decimal.format(boundary)} dias. Você está ${gap < 0.5 ? 'praticamente nela' : `${decimal.format(gap)} ${gap === 1 ? 'dia' : 'dias'} ${where}`}.`;
}

function Rhythm({ days }: { days: NonNullable<ReturnType<typeof lastThirtyDays>> }) {
  const used = days.filter((day) => day.used).length;
  const max = Math.max(1, ...days.map((day) => day.tokens));
  return <section className="maestro-panel" aria-labelledby="maestro-rhythm-heading">
    <div className="flex flex-wrap items-baseline justify-between gap-2">
      <h3 id="maestro-rhythm-heading" className="maestro-panel-title">Seu ritmo nos últimos 30 dias</h3>
      <p className="maestro-muted text-xs">{used} {used === 1 ? 'dia' : 'dias'} com uso · {30 - used} de pausa</p>
    </div>
    <div className="maestro-bars" role="img" aria-label={`${used} de 30 dias com uso de IA`}>
      {days.map((day) => <span key={day.day} title={`${shortDate.format(new Date(`${day.day}T00:00:00Z`))}: ${number.format(day.tokens)} tokens`}
        className={day.used ? 'is-used' : ''} style={day.used ? { height: `${Math.max(18, day.tokens / max * 100)}%` } : undefined} />)}
    </div>
    <div className="maestro-muted mt-2 flex justify-between text-xs"><span>há 30 dias</span><span>fim da janela</span></div>
  </section>;
}

function Orchestra({ tools }: { tools: Tools }) {
  const total = tools.reduce((sum, tool) => sum + tool.calls, 0);
  if (!total) return null;
  const shown = tools.slice(0, 5);
  const colors = ['var(--m-flame)', 'var(--m-sun)', 'var(--m-on-dark)', 'var(--m-teal-light)', 'var(--m-navy-deep)'];
  return <section className="maestro-panel text-center" aria-labelledby="maestro-orchestra-heading">
    <h3 id="maestro-orchestra-heading" className="maestro-panel-title">
      Sua orquestra · {tools.length} {tools.length === 1 ? 'ferramenta' : 'ferramentas'}
    </h3>
    <ul className="mt-4 flex flex-wrap justify-center gap-2" aria-label="Participação nas chamadas por ferramenta">
      {shown.map((tool, index) => <li key={tool.id} className={index === 0 ? 'maestro-chip is-lead' : 'maestro-chip'}>
        {tool.name} <span className="tabular-nums">{percent.format(tool.calls / total)}</span>
      </li>)}
    </ul>
    <div className="maestro-stack" aria-hidden="true">
      {shown.map((tool, index) => <span key={tool.id} style={{ width: `${tool.calls / total * 100}%`, background: colors[index] }} />)}
    </div>
    <p className="maestro-muted mt-3 text-xs">As ferramentas descrevem seu uso, mas não entram no cálculo do perfil.</p>
  </section>;
}

function InstrumentCard({ instrument, label }: { instrument: Instrument; label?: string }) {
  return <li className="maestro-mini">
    <InstrumentMascotThumb id={instrument.id} className="h-16 w-16" />
    <span className="text-sm font-semibold">{instrument.name}</span>
    {label && <span className="maestro-muted text-xs">{label}</span>}
  </li>;
}

export function ProfileStage({ firstName, profile, instrument, hours, lastDay, tools }: {
  firstName: string; profile: AiUsageInference; instrument: Instrument | null;
  hours: HourlyTokens[] | null; lastDay: string; tools: Tools | null;
}) {
  const days = lastThirtyDays(hours, lastDay);
  const title = instrument
    ? `${axisLabels.length[instrument.length]} e ${axisLabels.rhythm[instrument.rhythm]}`
    : profile.profile_name ?? 'Seu perfil';
  const tokens = profile.tokens_per_request_3m;
  const activeDays = profile.active_days_3m ?? null;
  const related = instrument ? neighbours(instrument) : null;

  return <article className="maestro-stage" aria-labelledby="profile-summary-heading">
    <Hero greeting={`Oi, ${firstName}! Seu perfil de uso é…`} title={title} instrument={instrument}>
      {instrument
        ? <ul className="maestro-tags">{instrument.tags.map((tag) => <li key={tag}>{tag}</li>)}</ul>
        : <p className="maestro-muted mt-4">{profile.profile_name}</p>}
    </Hero>

    {instrument && <div className="maestro-grid">
      <section className="maestro-panel" aria-labelledby="profile-metrics-heading">
        <h3 id="profile-metrics-heading" className="maestro-panel-title text-center">Seu jeito de tocar</h3>
        <AxisSlider left={`(E) ${axisLabels.length.E}`} right={`${axisLabels.length.B} (B)`}
          side={instrument.length === 'E' ? 'left' : 'right'}
          value={tokens ?? null} boundary={profile.tokens_per_request_3m_boundary ?? null}
          distance={tokensDistance(tokens ?? null, profile.tokens_per_request_3m_boundary)}
          detail={tokens == null ? 'Tamanho médio dos pedidos indisponível.' : `${number.format(tokens)} tokens por pedido, em média`} />
        <AxisSlider left={`(R) ${axisLabels.rhythm.R}`} right={`${axisLabels.rhythm.L} (L)`}
          side={instrument.rhythm === 'R' ? 'left' : 'right'}
          value={activeDays} boundary={profile.active_days_3m_boundary ?? null}
          distance={daysDistance(activeDays, profile.active_days_3m_boundary)}
          detail={activeDays == null ? 'Dias com uso indisponíveis.'
            : `${number.format(activeDays)} ${activeDays === 1 ? 'dia' : 'dias'} com uso nos três meses da janela`} />
        <details className="maestro-axis-legend">
          <summary>Como interpretar</summary>
          <div className="maestro-axis-comparison">
            <div><strong>(E) Extenso</strong><p>Você dá mais contexto e faz pedidos elaborados; as respostas tendem a ser longas.</p></div>
            <div><strong>(B) Breve</strong><p>Você vai direto ao ponto, com trocas mais curtas.</p></div>
          </div>
          <p className="maestro-axis-caption">É o tamanho de cada troca sua com a IA. Não quantas você teve.</p>
          <div className="maestro-axis-comparison">
            <div><strong>(R) Ritmado</strong><p>Você usa IA em mais dias, de forma distribuída.</p></div>
            <div><strong>(L) Livre</strong><p>Seu uso se concentra em menos dias, conforme o trabalho pede.</p></div>
          </div>
          <p className="maestro-axis-caption">É como o seu uso se distribui no tempo. Não o quanto você usa.</p>
          <p className="maestro-axis-note">Nenhum lado é melhor. São jeitos diferentes de usar IA, definidos em relação às pessoas da sua empresa no mesmo período.</p>
        </details>
      </section>
      <div className="grid content-start gap-4">
        <div className="maestro-flame-card">
          <p className="font-poppins text-xl font-semibold">{instrument.name}</p>
          <p className="mt-1 font-poppins text-lg font-semibold tracking-[0.3em]">{instrument.length}-{instrument.rhythm}</p>
          <p className="mt-2 text-xs opacity-90">{profile.profile_name}</p>
        </div>
        {tools?.[0] && <div className="maestro-panel text-center">
          <p className="text-sm font-semibold">Ferramenta solista</p>
          <p className="mt-1 font-poppins text-2xl font-semibold">{tools[0].name}</p>
        </div>}
      </div>
    </div>}

    {days && <Rhythm days={days} />}
    {tools && tools.length > 0 && <Orchestra tools={tools} />}

    {instrument && <section className="maestro-panel maestro-timbre" aria-labelledby="maestro-timbre-heading">
      <h3 id="maestro-timbre-heading" className="maestro-panel-title">Seu timbre</h3>
      <p>{instrument.timbre}</p>
    </section>}

    {related && <div className="grid gap-4 sm:grid-cols-2">
      <section className="maestro-panel text-center" aria-labelledby="maestro-duets-heading">
        <h3 id="maestro-duets-heading" className="maestro-panel-title">Duetos naturais</h3>
        <ul className="mt-4 flex justify-center gap-6">
          {related.duets.map((other) => <InstrumentCard key={other.id} instrument={other}
            label={other.length === instrument!.length ? `também ${axisLabels.length[other.length].toLowerCase()}` : `também ${axisLabels.rhythm[other.rhythm].toLowerCase()}`} />)}
        </ul>
      </section>
      <section className="maestro-panel text-center" aria-labelledby="maestro-contrast-heading">
        <h3 id="maestro-contrast-heading" className="maestro-panel-title">Timbre contrastante</h3>
        <ul className="mt-4 flex justify-center gap-6">
          {related.contrasts.map((other) => <InstrumentCard key={other.id} instrument={other} label="o outro lado nos dois eixos" />)}
        </ul>
      </section>
    </div>}
  </article>;
}

export function TuningStage({ firstName, reason }: { firstName: string; reason: string }) {
  return <article className="maestro-stage text-center" aria-labelledby="profile-summary-heading">
    <p className="maestro-greeting">Oi, {firstName}! Seu perfil de uso está…</p>
    <h2 id="profile-summary-heading" className="maestro-title">quase lá no palco</h2>
    <p className="maestro-muted mx-auto mt-3 max-w-xl">A orquestra está afinando. Cada músico encontra sua nota antes do concerto: ainda estamos ouvindo como você usa IA.</p>
    <p className="mx-auto mt-3 max-w-xl text-sm">{reason}</p>
    <svg viewBox="0 0 200 70" className="mx-auto mt-6 h-20 w-52" aria-hidden="true">
      {[12, 24, 36, 48, 60].map((y) => <line key={y} x1="0" x2="200" y1={y} y2={y} stroke="var(--m-on-dark)" strokeOpacity=".35" />)}
      <circle cx="30" cy="48" r="6" fill="var(--m-flame)" /><line x1="36" x2="36" y1="48" y2="20" stroke="var(--m-flame)" strokeWidth="2" />
      <circle cx="80" cy="36" r="6" fill="var(--m-sun)" /><line x1="86" x2="86" y1="36" y2="8" stroke="var(--m-sun)" strokeWidth="2" />
      <circle cx="130" cy="60" r="6" fill="var(--m-on-dark)" /><line x1="136" x2="136" y1="60" y2="32" stroke="var(--m-on-dark)" strokeWidth="2" />
      <circle cx="175" cy="24" r="6" fill="var(--m-teal-light)" /><line x1="181" x2="181" y1="24" y2="2" stroke="var(--m-teal-light)" strokeWidth="2" />
    </svg>
    <ol className="mt-6 grid gap-4 text-center sm:grid-cols-2">
      <li className="maestro-panel"><p className="maestro-step">1</p><p className="font-semibold">Alguns pedidos</p>
        <p className="maestro-muted text-sm">para ouvir se você escreve extenso ou breve</p></li>
      <li className="maestro-panel"><p className="maestro-step">2</p><p className="font-semibold">Alguns dias</p>
        <p className="maestro-muted text-sm">para sentir seu tempo: ritmado ou livre</p></li>
    </ol>
    <section className="maestro-panel mt-4" aria-labelledby="maestro-lineup-heading">
      <h3 id="maestro-lineup-heading" className="maestro-panel-title">Quem está afinando com você</h3>
      <ul className="mt-4 grid grid-cols-2 justify-items-center gap-6 sm:flex sm:flex-wrap sm:justify-center">
        {instrumentOrder.map((id) => <InstrumentCard key={id} instrument={instruments[id]} />)}
      </ul>
    </section>
  </article>;
}
