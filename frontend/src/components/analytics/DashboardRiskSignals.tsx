import { CircleAlert, CircleHelp, ShieldAlert, ShieldCheck, Siren, TriangleAlert } from 'lucide-react';
import type { DashboardData } from '../../services/dashboards';
import { deriveDashboardRiskSignals } from './dashboardInsights';

const icons = {
  risk: TriangleAlert,
  warning: CircleAlert,
  critical: Siren,
  clear: ShieldCheck,
  unknown: CircleHelp,
} as const;

const styles = {
  risk: 'border-amber-200 bg-amber-50 text-amber-950',
  warning: 'border-amber-200 bg-amber-50 text-amber-950',
  critical: 'border-rose-200 bg-rose-50 text-rose-950',
  clear: 'border-emerald-200 bg-emerald-50 text-emerald-950',
  unknown: 'border-slate-200 bg-slate-50 text-slate-700',
} as const;

export function DashboardRiskSignals({ data }: { data: DashboardData }) {
  const signals = deriveDashboardRiskSignals(data);

  return (
    <section aria-labelledby="risk-signals-title" className="mb-5 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start gap-3">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-amber-50 text-amber-700">
          <ShieldAlert size={20} aria-hidden="true" />
        </span>
        <div>
          <h2 id="risk-signals-title" className="font-poppins text-lg font-semibold text-maestro-navy">Sinais objetivos de atenção</h2>
          <p className="mt-1 text-xs leading-5 text-slate-500">
            Regras aplicadas aos indicadores do período {data.currentPeriod.label}. Os sinais explicam o resultado e não recomendam ações.
          </p>
        </div>
      </div>
      <div className="mt-4 grid gap-3 lg:grid-cols-3">
        {signals.map((signal) => {
          const Icon = icons[signal.state];
          return (
            <article key={signal.metricId} className={`rounded-xl border p-4 ${styles[signal.state]}`}>
              <div className="flex items-center gap-2">
                <Icon size={17} aria-hidden="true" />
                <h3 className="text-sm font-semibold">{signal.title}</h3>
              </div>
              <p className="mt-2 text-sm font-medium">{signal.result}</p>
              <p className="mt-2 text-xs leading-5 opacity-80">Regra: {signal.rule}</p>
              <p className="mt-1 text-xs opacity-80">{signal.coverage}</p>
            </article>
          );
        })}
      </div>
    </section>
  );
}
