import type { HourlyTokens } from '../../services/collaboratorHourlyTokens';

export type UsageDay = { date: string; tokens: number | null; hours: HourlyTokens[] };

export function monthShift(month: string, offset: number) {
  const [year, part] = month.split('-').map(Number);
  const date = new Date(0);
  date.setUTCFullYear(year, part - 1 + offset, 1);
  return date.toISOString().slice(0, 7);
}

export function daysInPeriod(from: string, to: string, hours: HourlyTokens[]): UsageDay[] {
  const byDate = new Map<string, HourlyTokens[]>();
  for (const hour of hours) {
    const entries = byDate.get(hour.dia);
    if (entries) entries.push(hour);
    else byDate.set(hour.dia, [hour]);
  }

  const days: UsageDay[] = [];
  const end = new Date(`${monthShift(to, 1)}-01T12:00:00Z`);
  for (let date = new Date(`${from}-01T12:00:00Z`); date < end; date.setUTCDate(date.getUTCDate() + 1)) {
    const key = date.toISOString().slice(0, 10);
    const entries = byDate.get(key) ?? [];
    const tokens = entries.some((entry) => entry.tokens === null)
      ? null : entries.reduce((sum, entry) => sum + (entry.tokens ?? 0), 0);
    days.push({ date: key, hours: entries, tokens });
  }
  return days;
}

export function weeklyTotals(days: UsageDay[]) {
  const weeks: Array<{ label: string; end: string; tokens: number | null }> = [];
  for (let index = 0; index < days.length; index += 7) {
    const slice = days.slice(index, index + 7);
    const tokens = slice.some((day) => day.tokens === null)
      ? null : slice.reduce((sum, day) => sum + (day.tokens ?? 0), 0);
    weeks.push({ label: slice[0].date, end: slice[slice.length - 1].date, tokens });
  }
  return weeks;
}
