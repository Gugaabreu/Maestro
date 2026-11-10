/**
 * Configuração declarativa da navegação.
 * O mesmo Sidebar recebe listas diferentes conforme o papel do usuário.
 */
import type { LucideIcon } from 'lucide-react';
import {
  BarChart3,
  Bot,
  Building2,
  ChartNoAxesCombined,
  CreditCard,
  FileUp,
  Gauge,
  IdCard,
  LayoutDashboard,
  Lightbulb,
  ShieldCheck,
  SlidersHorizontal,
  TriangleAlert,
  Trophy,
  UsersRound,
} from 'lucide-react';
import type { UserRole } from '../../types/auth';

export interface NavigationItem {
  label: string;
  icon: LucideIcon;
  to?: string;
  disabled?: boolean;
}

export type AdminNavigationSectionId = 'administration' | 'analytics';

export interface AdminNavigationSection {
  id: AdminNavigationSectionId;
  label: string;
  description: string;
  defaultTo: string;
  items: NavigationItem[];
}

export const adminNavigationSections: AdminNavigationSection[] = [
  {
    id: 'administration',
    label: 'Administração',
    description: 'Estrutura e acessos',
    defaultTo: '/admin/pessoas',
    items: [
      { label: 'Pessoas e acessos', icon: UsersRound, to: '/admin/pessoas' },
      { label: 'Empresas', icon: Building2, to: '/admin/empresas' },
      { label: 'Departamentos', icon: Building2, to: '/admin/departamentos' },
      { label: 'Cargos e funções', icon: IdCard, to: '/admin/cargos' },
      { label: 'Pesos do ranking', icon: SlidersHorizontal, to: '/admin/pesos-ranking' },
      { label: 'Políticas de acesso', icon: ShieldCheck, disabled: true },
      { label: 'Importações', icon: FileUp, to: '/admin/importacoes' },
    ],
  },
  {
    id: 'analytics',
    label: 'Análises',
    description: 'Indicadores e desempenho',
    defaultTo: '/admin/inicio',
    items: [
      { label: 'Página inicial', icon: LayoutDashboard, to: '/admin/inicio' },
      { label: 'Métricas', icon: ChartNoAxesCombined, to: '/admin/metricas' },
      { label: 'Dashboard', icon: BarChart3, to: '/admin/dashboard' },
      { label: 'Recomendações', icon: Lightbulb, disabled: true },
      { label: 'Alertas FinOps', icon: TriangleAlert, to: '/admin/alertas-finops' },
    ],
  },
];

export function adminSectionForPath(pathname: string) {
  return adminNavigationSections.find((section) =>
    section.items.some((item) => item.to && (pathname === item.to || pathname.startsWith(`${item.to}/`))),
  ) ?? adminNavigationSections[0];
}

/** Itens futuros permanecem visíveis para explicitar a arquitetura da informação. */
export const navigationByRole: Record<UserRole, NavigationItem[]> = {
  ADMIN: [
    ...adminNavigationSections[0].items,
  ],
  MANAGER: [
    { label: 'Painel do departamento', icon: LayoutDashboard, to: '/gestor/dashboard' },
    { label: 'Dashboard do departamento', icon: ChartNoAxesCombined, to: '/gestor/detalhes-de-uso' },
    { label: 'Meu uso', icon: Gauge, to: '/gestor/meu-uso' },
    { label: 'Equipe e ranking', icon: UsersRound, disabled: true },
    { label: 'Custos e ROI', icon: BarChart3, disabled: true },
    { label: 'Riscos', icon: TriangleAlert, disabled: true },
    { label: 'Recomendações', icon: Lightbulb, disabled: true },
  ],
  COLLABORATOR: [
    { label: 'Meu painel', icon: LayoutDashboard, to: '/colaborador/dashboard' },
    { label: 'Detalhes de uso', icon: ChartNoAxesCombined, to: '/colaborador/detalhes-de-uso' },
    { label: 'Gateway de IA', icon: Bot, disabled: true },
    { label: 'Meus AI Credits', icon: CreditCard, disabled: true },
    { label: 'Missões e capacitação', icon: Trophy, disabled: true },
    { label: 'Minha evolução', icon: Gauge, disabled: true },
  ],
};
