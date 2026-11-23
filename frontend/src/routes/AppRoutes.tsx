/**
 * Mapa central das URLs da aplicação.
 *
 * Este arquivo decide qual página renderizar, enquanto `ProtectedRoute` e
 * `RoleRoute` decidem se o usuário pode chegar até essa página.
 */
import { Navigate, Route, Routes } from 'react-router-dom';
import { Login } from '../pages/Login';
import { Profile } from '../pages/Profile';
import { AdminDashboard } from '../pages/admin/AdminDashboard';
import { AdminLearning } from '../pages/admin/AdminLearning';
import { JobRolesPage } from '../pages/admin/JobRolesPage';
import { RankingWeightsPage } from '../pages/admin/RankingWeightsPage';
import { AdminMetricsPage } from '../pages/admin/AdminMetricsPage';
import { AdminAnalyticsDashboard } from '../pages/admin/AdminAnalyticsDashboard';
import { DepartmentsPage } from '../pages/admin/DepartmentsPage';
import { ImportsPage } from '../pages/admin/ImportsPage';
import { PeopleAccessPage } from '../pages/admin/PeopleAccessPage';
import { ProcessOpportunitiesPage } from '../pages/admin/ProcessOpportunitiesPage';
import { CompaniesPage } from '../pages/admin/CompaniesPage';
import { CollaboratorDashboard } from '../pages/collaborator/CollaboratorDashboard';
import { CollaboratorLearning } from '../pages/collaborator/CollaboratorLearning';
import { CollaboratorUsageDetails } from '../pages/collaborator/CollaboratorUsageDetails';
import { CollaboratorUsageProfile } from '../pages/collaborator/CollaboratorUsageProfile';
import { ManagerDashboard } from '../pages/manager/ManagerDashboard';
import { ManagerLearning } from '../pages/manager/ManagerLearning';
import { ManagerUsageDetails } from '../pages/manager/ManagerUsageDetails';
import { ManagerMyUsage } from '../pages/manager/ManagerMyUsage';
import { useAuthStore } from '../store/authStore';
import { dashboardPathByRole } from '../types/auth';
import { ProtectedRoute } from './ProtectedRoute';
import { RoleRoute } from './RoleRoute';

function DashboardRedirect() {
  // `/dashboard` é uma entrada genérica; o papel do usuário determina o
  // dashboard real para o qual ele deve ser enviado.
  const user = useAuthStore((state) => state.user);
  return <Navigate to={user ? dashboardPathByRole[user.role] : '/login'} replace />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/admin/cargos" element={<RoleRoute allowedRoles={['ADMIN']}><JobRolesPage /></RoleRoute>} />
      <Route path="/admin/pesos-ranking" element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['TENANT_ADMIN']}><RankingWeightsPage /></RoleRoute>} />
      <Route path="/dashboard" element={<DashboardRedirect />} />
      <Route
        path="/admin/inicio"
        element={<RoleRoute allowedRoles={['ADMIN']}><AdminDashboard /></RoleRoute>}
      />
      <Route path="/admin/metricas" element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['TENANT_ADMIN']}><AdminMetricsPage /></RoleRoute>} />
      <Route path="/admin/aprendizado" element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['TENANT_ADMIN']}><AdminLearning /></RoleRoute>} />
      <Route path="/admin/dashboard" element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['TENANT_ADMIN']}><AdminAnalyticsDashboard /></RoleRoute>} />
      <Route path="/admin/oportunidades-processos" element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['TENANT_ADMIN']}><ProcessOpportunitiesPage /></RoleRoute>} />
      <Route
        path="/admin/pessoas"
        element={<RoleRoute allowedRoles={['ADMIN']}><PeopleAccessPage /></RoleRoute>}
      />
      <Route
        path="/admin/empresas"
        element={<RoleRoute allowedRoles={['ADMIN']} allowedAccessRoles={['PLATFORM_ADMIN']}><CompaniesPage /></RoleRoute>}
      />
      <Route
        path="/admin/departamentos"
        element={<RoleRoute allowedRoles={['ADMIN']}><DepartmentsPage /></RoleRoute>}
      />
      <Route
        path="/admin/importacoes"
        element={<RoleRoute allowedRoles={['ADMIN']}><ImportsPage /></RoleRoute>}
      />
      <Route
        path="/gestor/dashboard"
        element={<RoleRoute allowedRoles={['MANAGER']}><ManagerDashboard /></RoleRoute>}
      />
      <Route path="/gestor/aprendizado" element={<RoleRoute allowedRoles={['MANAGER']}><ManagerLearning /></RoleRoute>} />
        <Route
          path="/gestor/detalhes-de-uso"
          element={<RoleRoute allowedRoles={['MANAGER']}><ManagerUsageDetails /></RoleRoute>}
        />
      <Route
        path="/gestor/meu-uso"
        element={<RoleRoute allowedRoles={['MANAGER']}><ManagerMyUsage /></RoleRoute>}
      />
      <Route
        path="/colaborador/dashboard"
        element={<RoleRoute allowedRoles={['COLLABORATOR']}><CollaboratorDashboard /></RoleRoute>}
      />
      <Route
        path="/colaborador/aprendizado"
        element={<RoleRoute allowedRoles={['COLLABORATOR']}><CollaboratorLearning /></RoleRoute>}
      />
      <Route
        path="/colaborador/detalhes-de-uso"
        element={<RoleRoute allowedRoles={['COLLABORATOR']}><CollaboratorUsageDetails /></RoleRoute>}
      />
      <Route
        path="/colaborador/perfil-de-uso"
        element={<RoleRoute allowedRoles={['COLLABORATOR']}><CollaboratorUsageProfile /></RoleRoute>}
      />
      <Route
        path="/meu-perfil"
        element={
          <ProtectedRoute>
            <Profile />
          </ProtectedRoute>
        }
      />
      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  );
}
