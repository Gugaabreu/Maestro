import { LearningCatalog } from '../../components/learning/LearningCatalog';

export function AdminLearning() {
  return <LearningCatalog contexto={{ tela: 'PAINEL_ADMIN' }} returnTo="/admin/inicio" title="Aprender com o Maestro"
    description="Escolha uma lição para interpretar os indicadores autorizados da empresa e apoiar decisões responsáveis." />;
}
