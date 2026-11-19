import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { lastCompleteMonth } from './analysisFilters';

interface CollaboratorFilters {
  scope: string;
  referenceMonth: string;
  months: 2 | 3 | 6;
  setScope: (scope: string) => void;
  setReferenceMonth: (month: string) => void;
  setMonths: (months: 2 | 3 | 6) => void;
  clear: () => void;
}

export const useCollaboratorFilters = create<CollaboratorFilters>()(persist((set) => ({
  scope: '', referenceMonth: lastCompleteMonth, months: 2,
  setScope: (scope) => set((state) => state.scope === scope ? state : { scope, referenceMonth: lastCompleteMonth, months: 2 }),
  setReferenceMonth: (referenceMonth) => set({ referenceMonth }),
  setMonths: (months) => set({ months }),
  clear: () => set({ scope: '', referenceMonth: lastCompleteMonth, months: 2 }),
}), { name: 'maestro-collaborator-filters', storage: createJSONStorage(() => sessionStorage) }));

export const collaboratorDashboardPeriod = (months: 2 | 3 | 6) => ({
  2: 'BIMONTHLY', 3: 'QUARTERLY', 6: 'SEMESTERLY',
} as const)[months];
