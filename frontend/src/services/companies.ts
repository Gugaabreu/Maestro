import { apiRequest } from './api';

export interface CompanyRecord {
  id: string;
  nome: string;
  setor: string;
  porte: string;
  quantidadeColaboradores: number;
}

export interface SaveCompanyRequest {
  id?: string;
  nome: string;
  setor: string;
  porte: string;
  quantidadeColaboradores: number;
}

export function listCompanies(signal?: AbortSignal) {
  return apiRequest<CompanyRecord[]>('/api/bff/admin/companies', { signal });
}

export function createCompany(company: SaveCompanyRequest) {
  return apiRequest<CompanyRecord>('/api/bff/admin/companies', {
    method: 'POST', body: JSON.stringify(company),
  });
}

export function updateCompany(companyId: string, company: SaveCompanyRequest) {
  return apiRequest<CompanyRecord>(`/api/bff/admin/companies/${encodeURIComponent(companyId)}`, {
    method: 'PUT', body: JSON.stringify({
      nome: company.nome,
      setor: company.setor,
      porte: company.porte,
      quantidadeColaboradores: company.quantidadeColaboradores,
    }),
  });
}

export function deleteCompany(companyId: string) {
  return apiRequest<void>(`/api/bff/admin/companies/${encodeURIComponent(companyId)}`, {
    method: 'DELETE',
  });
}
