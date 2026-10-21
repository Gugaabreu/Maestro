const PERIOD_MONTHS = Object.freeze({ BIMONTHLY: 2, QUARTERLY: 3, SEMESTERLY: 6 });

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

/** Uses the latest completed calendar months and the immediately preceding window. */
export function dashboardPeriodRanges(period, now = new Date()) {
  const months = PERIOD_MONTHS[period];
  if (!months) throw new TypeError('Período inválido.');

  const currentEnd = monthStart(now);
  const currentStart = addMonths(currentEnd, -months);
  const previousStart = addMonths(currentStart, -months);
  return {
    current: { inicio: toLocalDateTime(currentStart), fim: toLocalDateTime(currentEnd) },
    previous: { inicio: toLocalDateTime(previousStart), fim: toLocalDateTime(currentStart) },
  };
}
