import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';

export interface PlatformCompanyContext {
  id: string;
  name: string;
}

interface PlatformCompanyState {
  selectedCompany: PlatformCompanyContext | null;
  selectCompany: (company: PlatformCompanyContext | null) => void;
  clearCompany: () => void;
}

/** Empresa que o moderador está administrando durante a navegação atual. */
export const usePlatformCompanyStore = create<PlatformCompanyState>()(persist(
  (set) => ({
    selectedCompany: null,
    selectCompany: (selectedCompany) => set({ selectedCompany }),
    clearCompany: () => set({ selectedCompany: null }),
  }),
  {
    name: 'maestro-platform-company',
    storage: createJSONStorage(() => sessionStorage),
  },
));
