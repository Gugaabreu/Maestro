const PERIOD_MONTHS = Object.freeze({ MONTHLY: 1, BIMONTHLY: 2, QUARTERLY: 3, SEMESTERLY: 6 });

function monthStart(date) {
  return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), 1));
}

function addMonths(date, months) {
  return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + months, 1));
}

function toLocalDateTime(date) {
  return `${date.toISOString().slice(0, 10)}T00:00:00`;
}

export function parseDashboardPeriod(value) {
  return Object.hasOwn(PERIOD_MONTHS, value) ? value : null;
}

/** Allows a trusted environment to freeze dashboard windows without exposing date manipulation to clients. */
export function createDashboardClock(referenceDate) {
  if (referenceDate === undefined || referenceDate === null || String(referenceDate).trim() === '') {
    return () => new Date();
  }
  const normalized = String(referenceDate).trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(normalized)) {
    throw new TypeError('BFF_DASHBOARD_REFERENCE_DATE deve usar o formato YYYY-MM-DD.');
  }
  const fixed = new Date(`${normalized}T00:00:00.000Z`);
  if (Number.isNaN(fixed.getTime()) || fixed.toISOString().slice(0, 10) !== normalized) {
    throw new TypeError('BFF_DASHBOARD_REFERENCE_DATE contém uma data inválida.');
  }
  return () => new Date(fixed.getTime());
}

/** Uses the latest completed calendar months and the immediately preceding window. */
export function dashboardPeriodRanges(period, now = new Date(), referenceMonth) {
  const months = PERIOD_MONTHS[period];
  if (!months) throw new TypeError('Período inválido.');
  if (referenceMonth !== undefined && (!/^\d{4}-(0[1-9]|1[0-2])$/.test(referenceMonth)
    || referenceMonth >= now.toISOString().slice(0, 7))) {
    throw new TypeError('Escolha um mês completo anterior ao mês atual.');
  }
  const currentEnd = referenceMonth
    ? addMonths(new Date(`${referenceMonth}-01T00:00:00.000Z`), 1)
    : monthStart(now);
  const currentStart = addMonths(currentEnd, -months);
  const previousStart = addMonths(currentStart, -months);
  return {
    current: { inicio: toLocalDateTime(currentStart), fim: toLocalDateTime(currentEnd) },
    previous: { inicio: toLocalDateTime(previousStart), fim: toLocalDateTime(currentStart) },
  };
}
