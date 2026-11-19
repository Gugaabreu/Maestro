import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { dashboardPeriodFor, lastCompleteMonth } from './analysisFilters';

export type ManagerMonths = 1 | 2 | 3 | 6;

interface ManagerFilters {
  scope: string;
  referenceMonth: string;
  months: ManagerMonths;
  setScope: (scope: string) => void;
  setReferenceMonth: (month: string) => void;
  setMonths: (months: ManagerMonths) => void;
  clear: () => void;
}

export const useManagerFilters = create<ManagerFilters>()(persist((set) => ({
  scope: '', referenceMonth: lastCompleteMonth, months: 3,
  setScope: (scope) => set((state) => state.scope === scope ? state : { scope, referenceMonth: lastCompleteMonth, months: 3 }),
  setReferenceMonth: (referenceMonth) => set({ referenceMonth }),
  setMonths: (months) => set({ months }),
  clear: () => set({ scope: '', referenceMonth: lastCompleteMonth, months: 3 }),
}), { name: 'maestro-manager-filters', storage: createJSONStorage(() => sessionStorage) }));

export const managerDashboardPeriod = (months: ManagerMonths) => dashboardPeriodFor(months);
