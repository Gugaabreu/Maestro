import { RankingWeightsSettings } from '../../components/analytics/RankingWeightsSettings';
import { RecurrenceAgentSettings } from '../../components/analytics/RecurrenceAgentSettings';
import { AppShell } from '../../components/layout/AppShell';
import { useAuthStore } from '../../store/authStore';

export function RankingWeightsPage() {
  const user = useAuthStore((state) => state.user);
  if (!user) return null;
  return <AppShell user={user}><section className="mx-auto max-w-6xl pb-8">
    <header><p className="text-sm font-semibold text-maestro-teal">Administração</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Configurações</h1><p className="mt-2 text-sm text-slate-500">Ajuste o ranking e as regras de ativação do agente da empresa.</p></header>
    <div className="mt-7"><RankingWeightsSettings /><RecurrenceAgentSettings /></div>
  </section></AppShell>;
}
