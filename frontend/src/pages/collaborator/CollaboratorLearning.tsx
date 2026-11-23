import { LearningCatalog } from '../../components/learning/LearningCatalog';

export function CollaboratorLearning() {
  return <LearningCatalog contexto={{ tela: 'PAINEL_COLABORADOR' }} returnTo="/colaborador/dashboard"
    title="Praticar com o Maestro"
    description="Escolha uma lição curta para praticar técnicas de uso de IA com exemplos fictícios." />;
}
