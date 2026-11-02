import { RankingWeightsSettings } from '../../components/analytics/RankingWeightsSettings';
import { AppShell } from '../../components/layout/AppShell';
import { useAuthStore } from '../../store/authStore';

export function RankingWeightsPage() {
  const user = useAuthStore((state) => state.user);
  if (!user) return null;
  return <AppShell user={user}><section className="mx-auto max-w-6xl pb-8">
    <header><p className="text-sm font-semibold text-maestro-teal">Administração</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Pesos do ranking</h1><p className="mt-2 text-sm text-slate-500">Configure a importância de cada métrica para a sua empresa.</p></header>
    <div className="mt-7"><RankingWeightsSettings /></div>
  </section></AppShell>;
}
