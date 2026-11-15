/**
 * Configuração declarativa da navegação.
 * O mesmo Sidebar recebe listas diferentes conforme o papel do usuário.
 */
import type { LucideIcon } from 'lucide-react';
import {
  BarChart3,
  Building2,
  ChartNoAxesCombined,
  FileUp,
  Fingerprint,
  Gauge,
  IdCard,
  LayoutDashboard,
  Lightbulb,
  SlidersHorizontal,
  TriangleAlert,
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
      { label: 'Recomendações', icon: Lightbulb, to: '/admin/oportunidades-processos' },
      { label: 'Alertas FinOps', icon: TriangleAlert, to: '/admin/alertas-finops' },
    ],
  },
];

export function adminSectionForPath(pathname: string) {
  return adminNavigationSections.find((section) =>
    section.items.some((item) => item.to && (pathname === item.to || pathname.startsWith(`${item.to}/`))),
  ) ?? adminNavigationSections[0];
}

/** Apenas destinos implementados aparecem na navegação de cada perfil. */
export const navigationByRole: Record<UserRole, NavigationItem[]> = {
  ADMIN: [
    ...adminNavigationSections[0].items,
  ],
  MANAGER: [
    { label: 'Painel do departamento', icon: LayoutDashboard, to: '/gestor/dashboard' },
    { label: 'Dashboard do departamento', icon: ChartNoAxesCombined, to: '/gestor/detalhes-de-uso' },
    { label: 'Meu uso', icon: Gauge, to: '/gestor/meu-uso' },
  ],
  COLLABORATOR: [
    { label: 'Meu painel', icon: LayoutDashboard, to: '/colaborador/dashboard' },
    { label: 'Detalhes de uso', icon: ChartNoAxesCombined, to: '/colaborador/detalhes-de-uso' },
    { label: 'Meu perfil de uso', icon: Fingerprint, to: '/colaborador/perfil-de-uso' },
  ],
};
