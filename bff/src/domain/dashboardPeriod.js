const SUPPORTED_PERIODS = new Set(['BIMONTHLY', 'QUARTERLY', 'SEMESTERLY']);

export function parseDashboardPeriod(value) {
  if (typeof value !== 'string' || !SUPPORTED_PERIODS.has(value)) {
    return null;
  }

  return value;
}
