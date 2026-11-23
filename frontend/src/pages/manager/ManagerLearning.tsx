import { LearningCatalog } from '../../components/learning/LearningCatalog';
import { firstMonth } from '../../store/analysisFilters';
import { useManagerFilters } from '../../store/managerFilters';

function proximoMes(referenceMonth: string) {
  const [year, month] = referenceMonth.split('-').map(Number);
  return new Date(Date.UTC(year, month, 1)).toISOString().slice(0, 10);
}

export function ManagerLearning() {
  const referenceMonth = useManagerFilters(state => state.referenceMonth);
  const months = useManagerFilters(state => state.months);
  return <LearningCatalog contexto={{ tela: 'PAINEL_GESTOR', from: firstMonth(referenceMonth, months) + '-01', to: proximoMes(referenceMonth) }}
    returnTo="/gestor/dashboard" title="Aprender com o Maestro"
    description="Escolha uma lição para interpretar os indicadores da equipe sem expor dados individuais." />;
}
