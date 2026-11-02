import { apiRequest } from './api';

export function saveJobRole(companyId: string, nome: string, id?: string) {
  const base = `/api/bff/admin/companies/${encodeURIComponent(companyId)}/job-roles`;
  return apiRequest(id ? `${base}/${encodeURIComponent(id)}` : base, {
    method: id ? 'PUT' : 'POST',
    body: JSON.stringify(id ? { nome } : { id: crypto.randomUUID(), nome }),
  });
}
