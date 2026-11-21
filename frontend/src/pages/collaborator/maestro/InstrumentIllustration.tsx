import type { InstrumentId } from './instruments';

/** Ilustrações dos instrumentos, adaptadas da referência visual feita no Lovable. */
export function InstrumentIllustration({ id, className = '' }: { id: InstrumentId; className?: string }) {
  return <svg viewBox="0 0 200 200" fill="none" className={className} aria-hidden="true" focusable="false">
    {id === 'EL' && <>
      <path d="M50 175 L50 40 Q120 20 160 70 Q130 120 150 175Z" stroke="var(--m-sun)" strokeWidth="10" strokeLinejoin="round" />
      {[62, 73, 84, 95, 106, 117, 128, 139].map((x, i) =>
        <line key={x} x1={x} y1={[42, 45, 48, 51, 54, 63, 72, 81][i]} x2={x} y2="172" stroke="var(--m-on-dark)" strokeWidth="1.5" />)}
      <circle cx="50" cy="40" r="9" fill="var(--m-flame)" />
      <circle cx="170" cy="40" r="5" fill="var(--m-on-dark)" />
      <circle cx="182" cy="62" r="3" fill="var(--m-on-dark)" />
    </>}
    {id === 'ER' && <>
      <line x1="100" y1="15" x2="100" y2="190" stroke="var(--m-sun)" strokeWidth="4" />
      <path d="M100 60c-30 0-40 20-30 40-18 12-22 50 2 70 14 10 42 10 56 0 24-20 20-58 2-70 10-20 0-40-30-40Z" fill="var(--m-flame)" />
      <path d="M86 120c4 8 4 16 0 24M114 120c-4 8-4 16 0 24" stroke="var(--m-navy)" strokeWidth="3" />
      {[94, 98, 102, 106].map((x) => <line key={x} x1={x} y1="30" x2={x} y2="165" stroke="var(--m-on-dark)" strokeWidth="1" />)}
      <line x1="30" y1="150" x2="175" y2="90" stroke="var(--m-on-dark)" strokeWidth="3" strokeLinecap="round" />
    </>}
    {id === 'BR' && <>
      <g transform="rotate(-30 100 100)">
        <path d="M100 50c-22 0-30 16-22 32-14 10-16 40 2 56 10 8 30 8 40 0 18-16 16-46 2-56 8-16 0-32-22-32Z" fill="var(--m-sun)" />
        <rect x="96" y="8" width="8" height="60" rx="3" fill="var(--m-navy-deep)" />
        <circle cx="100" cy="10" r="7" fill="var(--m-navy-deep)" />
        <path d="M90 110c3 5 3 10 0 15M110 110c-3 5-3 10 0 15" stroke="var(--m-navy-deep)" strokeWidth="2.5" />
      </g>
      <line x1="20" y1="60" x2="190" y2="150" stroke="var(--m-on-dark)" strokeWidth="3" strokeLinecap="round" />
      <path d="M150 30l4 10 10 4-10 4-4 10-4-10-10-4 10-4Z" fill="var(--m-on-dark)" />
    </>}
    {id === 'BL' && <>
      <rect x="15" y="92" width="170" height="16" rx="8" transform="rotate(-18 100 100)" fill="var(--m-on-dark)" />
      {[[50, 113], [72, 106], [94, 99], [116, 92], [138, 85]].map(([cx, cy]) =>
        <circle key={cx} cx={cx} cy={cy} r="4" fill="var(--m-flame)" />)}
      <path d="M30 60q10-14 20 0t20 0t20 0" stroke="var(--m-sun)" strokeWidth="4" strokeLinecap="round" />
      <path d="M120 160q10-14 20 0t20 0" stroke="var(--m-teal-light)" strokeWidth="4" strokeLinecap="round" />
    </>}
  </svg>;
}
