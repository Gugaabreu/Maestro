import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';

const now = new Date();
export const currentMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
const defaultMonth = new Date(now.getFullYear(), now.getMonth() - 1, 1);
export const lastCompleteMonth = `${defaultMonth.getFullYear()}-${String(defaultMonth.getMonth() + 1).padStart(2, '0')}`;

interface AnalysisFilters {
  companyId: string;
  referenceMonth: string;
  months: number;
  departmentId: string;
  setCompany: (companyId: string) => void;
  setReferenceMonth: (value: string) => void;
  setMonths: (value: number) => void;
  setDepartmentId: (value: string) => void;
  clear: () => void;
}

export const useAnalysisFilters = create<AnalysisFilters>()(persist((set) => ({
  companyId: '', referenceMonth: lastCompleteMonth, months: 6, departmentId: '',
  setCompany: (companyId) => set(state => state.companyId === companyId ? state : {
    companyId, referenceMonth: lastCompleteMonth, months: 6, departmentId: '',
  }),
  setReferenceMonth: (referenceMonth) => set({ referenceMonth }),
  setMonths: (months) => set({ months }),
  setDepartmentId: (departmentId) => set({ departmentId }),
  clear: () => set({ companyId: '', referenceMonth: lastCompleteMonth, months: 6, departmentId: '' }),
}), { name: 'maestro-analysis-filters', storage: createJSONStorage(() => sessionStorage) }));

export const dashboardPeriodFor = (months: number) => ({ 1: 'MONTHLY', 2: 'BIMONTHLY', 3: 'QUARTERLY', 6: 'SEMESTERLY' } as const)[months as 1 | 2 | 3 | 6] ?? 'SEMESTERLY';

export function firstMonth(referenceMonth: string, months: number) {
  const [year, month] = referenceMonth.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - months, 1));
  return date.toISOString().slice(0, 7);
}
