import { apiRequest } from './api';

export interface DepartmentRecord {
  id: string;
  empresaId: string;
  empresaNome: string;
  nome: string;
  gerenteId: string | null;
  gerenteNome: string | null;
  gerenteEmail: string | null;
  colaboradoresAtivos: number;
  ativo: boolean;
}

export interface DepartmentMember {
  id: string;
  nome: string;
  email: string | null;
  cargo: string;
  senioridade: string;
  ativo: boolean;
}

export interface DepartmentDetails {
  departamento: DepartmentRecord;
  membros: DepartmentMember[];
}

export interface DepartmentOption {
  id: string;
  nome: string;
  empresaId: string;
  departamentoId: string | null;
}

export interface DepartmentCatalogs {
  empresas: DepartmentOption[];
  gerentes: DepartmentOption[];
}

export interface DepartmentPage {
  itens: DepartmentRecord[];
  total: number;
  pagina: number;
  tamanho: number;
  totalPaginas: number;
}

export interface SaveDepartmentRequest {
  id: string;
  empresaId: string;
  nome: string;
  gerenteId?: string;
  ativo: boolean;
}

export interface DepartmentFilters {
  nome?: string;
  empresas?: string[];
  gerentes?: string[];
  ativo?: boolean;
  pagina: number;
  tamanho: number;
  ordenarPor: 'nome' | 'empresa' | 'gerente' | 'colaboradores' | 'status';
  crescente: boolean;
}

function appendMany(params: URLSearchParams, name: string, values?: string[]) {
  values?.forEach((value) => params.append(name, value));
}

export function listDepartments(filters: DepartmentFilters, signal?: AbortSignal) {
  const params = new URLSearchParams({
    pagina: String(filters.pagina), tamanho: String(filters.tamanho),
    ordenarPor: filters.ordenarPor, crescente: String(filters.crescente),
  });
  if (filters.nome) params.set('nome', filters.nome);
  if (filters.ativo !== undefined) params.set('ativo', String(filters.ativo));
  appendMany(params, 'empresa', filters.empresas);
  appendMany(params, 'gerente', filters.gerentes);
  return apiRequest<DepartmentPage>(`/api/bff/admin/departments?${params}`, { signal });
}

export function getDepartmentCatalogs(companyId?: string, signal?: AbortSignal) {
  const params = companyId ? `?empresa=${encodeURIComponent(companyId)}` : '';
  return apiRequest<DepartmentCatalogs>(`/api/bff/admin/departments/catalogs${params}`, { signal });
}

export function getDepartment(empresaId: string, departamentoId: string) {
  return apiRequest<DepartmentDetails>(`/api/bff/admin/departments/${encodeURIComponent(empresaId)}/${encodeURIComponent(departamentoId)}`);
}

export function createDepartment(request: SaveDepartmentRequest) {
  return apiRequest<DepartmentRecord>('/api/bff/admin/departments', {
    method: 'POST', body: JSON.stringify(request),
  });
}

export function updateDepartment(empresaId: string, departamentoId: string, request: SaveDepartmentRequest) {
  return apiRequest<DepartmentRecord>(`/api/bff/admin/departments/${encodeURIComponent(empresaId)}/${encodeURIComponent(departamentoId)}`, {
    method: 'PUT', body: JSON.stringify(request),
  });
}

export function updateDepartmentStatus(empresaId: string, departamentoId: string, ativo: boolean) {
  return apiRequest(`/api/bff/admin/departments/${encodeURIComponent(empresaId)}/${encodeURIComponent(departamentoId)}/status`, {
    method: 'PATCH', body: JSON.stringify({ ativo }),
  });
}
