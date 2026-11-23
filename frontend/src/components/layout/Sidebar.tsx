/** Menu lateral responsivo com navegação desktop e drawer modal no mobile. */
import { useEffect, useState } from 'react';
import { X } from 'lucide-react';
import { NavLink } from 'react-router-dom';
import { useModalFocus } from '../../hooks/useModalFocus';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { currentMonth, lastCompleteMonth, useAnalysisFilters } from '../../store/analysisFilters';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { useManagerFilters, type ManagerMonths } from '../../store/managerFilters';
import type { NavigationItem } from './navigation';

interface SidebarProps {
  items: NavigationItem[];
  isMobileOpen: boolean;
  onClose: () => void;
  sectionTitle?: string;
  sectionDescription?: string;
  analysisCompanyId?: string;
  collaboratorScope?: string;
  managerScope?: string;
}

interface SidebarContentProps extends Pick<SidebarProps, 'items' | 'onClose' | 'sectionTitle' | 'sectionDescription' | 'analysisCompanyId' | 'collaboratorScope' | 'managerScope'> {
  showClose: boolean;
}

function SidebarContent({ items, onClose, sectionTitle, sectionDescription, analysisCompanyId, collaboratorScope, managerScope, showClose }: SidebarContentProps) {
  return (
    <>
      <div className="flex h-20 shrink-0 items-center justify-between border-b border-white/10 px-7">
        <span className="font-poppins text-[26px] font-semibold tracking-[-0.05em]">
          Maestro<span className="text-maestro-orange">.</span>
        </span>
        {showClose && (
          <button type="button" aria-label="Fechar menu" className="rounded-md p-2 text-white/70 transition hover:bg-white/10 hover:text-white" onClick={onClose}>
            <X size={20} aria-hidden="true" />
          </button>
        )}
      </div>
      <nav className="flex-1 overflow-y-auto px-4 py-5" aria-label="Navegação principal">
        {sectionTitle && (
          <div className="mb-5 px-4">
            <p className="font-poppins text-base font-semibold text-white">{sectionTitle}</p>
            <p className="mt-1 text-xs text-white/45">{sectionDescription}</p>
          </div>
        )}
        <ul className="space-y-1.5">
          {items.map((item) => {
            const Icon = item.icon;
            const itemClassName = 'flex min-h-12 w-full items-center gap-3 rounded-xl px-4 text-left font-inter text-sm font-semibold transition';
            if (item.disabled || !item.to) {
              return <li key={item.label}><span title="Disponível em uma próxima etapa" aria-disabled="true" className={`${itemClassName} cursor-not-allowed text-white/42`}><Icon size={20} strokeWidth={1.8} aria-hidden="true" />{item.label}</span></li>;
            }
            return (
              <li key={item.label}>
                <NavLink to={item.to} onClick={onClose} className={({ isActive }) => `${itemClassName} ${isActive ? 'border-l-4 border-maestro-orange bg-white/[0.08] pl-3 text-white' : 'text-white/62 hover:bg-white/[0.06] hover:text-white'}`}>
                  {({ isActive }) => <><Icon className={isActive ? 'text-maestro-orange' : ''} size={20} strokeWidth={1.8} aria-hidden="true" />{item.label}</>}
                </NavLink>
              </li>
            );
          })}
        </ul>
      </nav>
      {sectionTitle === 'Análises' && analysisCompanyId && <AnalysisFilterControls companyId={analysisCompanyId} />}
      {collaboratorScope && <CollaboratorFilterControls scope={collaboratorScope} />}
      {managerScope && <ManagerFilterControls scope={managerScope} />}
    </>
  );
}

function ManagerFilterControls({ scope }: { scope: string }) {
  const referenceMonth = useManagerFilters(state => state.referenceMonth);
  const months = useManagerFilters(state => state.months);
  const setScope = useManagerFilters(state => state.setScope);
  const setReferenceMonth = useManagerFilters(state => state.setReferenceMonth);
  const setMonths = useManagerFilters(state => state.setMonths);
  useEffect(() => { setScope(scope); }, [scope, setScope]);
  const field = 'mt-1 w-full rounded-lg border border-white bg-white px-2 py-2 text-sm text-maestro-navy [color-scheme:light] focus:outline-none focus:ring-2 focus:ring-[#ffbc11]';
  return <div className="shrink-0 border-t border-white/10 px-5 py-4 text-white">
    <p className="mb-3 text-xs font-semibold uppercase tracking-widest text-[#dce9bd]">Período das análises</p>
    <div className="grid gap-3">
      <label className="text-xs text-white/70">Até o mês<input aria-label="Até o mês do gestor" type="month" max={lastCompleteMonth} value={referenceMonth} onChange={event => { if (event.target.value && event.target.value <= lastCompleteMonth) setReferenceMonth(event.target.value); }} className={field} /></label>
      <label className="text-xs text-white/70">Período<select aria-label="Período do gestor" value={months} onChange={event => setMonths(Number(event.target.value) as ManagerMonths)} className={field}><option value={1}>1 mês</option><option value={2}>2 meses</option><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label>
    </div>
    <p className="mt-3 text-xs leading-5 text-white/60">Os perfis de uso consideram sempre três meses completos até o mês escolhido.</p>
  </div>;
}

function CollaboratorFilterControls({ scope }: { scope: string }) {
  const referenceMonth = useCollaboratorFilters(state => state.referenceMonth);
  const months = useCollaboratorFilters(state => state.months);
  const setScope = useCollaboratorFilters(state => state.setScope);
  const setReferenceMonth = useCollaboratorFilters(state => state.setReferenceMonth);
  const setMonths = useCollaboratorFilters(state => state.setMonths);
  useEffect(() => { setScope(scope); }, [scope, setScope]);
  const field = 'mt-1 w-full rounded-lg border border-white bg-white px-2 py-2 text-sm text-maestro-navy [color-scheme:light] focus:outline-none focus:ring-2 focus:ring-[#ffbc11]';
  return <div className="shrink-0 border-t border-white/10 px-5 py-4 text-white">
    <p className="mb-3 text-xs font-semibold uppercase tracking-widest text-[#dce9bd]">Período do meu uso</p>
    <div className="grid gap-3">
      <label className="text-xs text-white/70">Até o mês<input aria-label="Até o mês do meu uso" type="month" max={lastCompleteMonth} value={referenceMonth} onChange={event => { if (event.target.value && event.target.value <= lastCompleteMonth) setReferenceMonth(event.target.value); }} className={field} /></label>
      <label className="text-xs text-white/70">Período<select aria-label="Período do meu uso" value={months} onChange={event => setMonths(Number(event.target.value) as 2 | 3 | 6)} className={field}><option value={2}>2 meses</option><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label>
    </div>
    <p className="mt-3 text-xs leading-5 text-white/60">O perfil de uso considera sempre três meses completos até o mês escolhido.</p>
  </div>;
}

function AnalysisFilterControls({ companyId }: { companyId: string }) {
  const referenceMonth = useAnalysisFilters(state => state.referenceMonth);
  const months = useAnalysisFilters(state => state.months);
  const departmentId = useAnalysisFilters(state => state.departmentId);
  const setCompany = useAnalysisFilters(state => state.setCompany);
  const setReferenceMonth = useAnalysisFilters(state => state.setReferenceMonth);
  const setMonths = useAnalysisFilters(state => state.setMonths);
  const setDepartmentId = useAnalysisFilters(state => state.setDepartmentId);
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [error, setError] = useState(false);
  useEffect(() => { setCompany(companyId); }, [companyId, setCompany]);
  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      const all: DepartmentRecord[] = [];
      let page = 0; let totalPages = 1;
      while (page < totalPages) {
        const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, controller.signal);
        all.push(...result.itens.filter(item => item.ativo));
        totalPages = result.totalPaginas; page += 1;
      }
      if (!controller.signal.aborted) setDepartments(all);
    }
    void load().catch(() => { if (!controller.signal.aborted) setError(true); });
    return () => controller.abort();
  }, [companyId]);
  const field = 'mt-1 w-full rounded-lg border border-white bg-white px-2 py-2 text-sm text-maestro-navy [color-scheme:light] focus:outline-none focus:ring-2 focus:ring-[#ffbc11]';
  return <div className="max-h-[48vh] shrink-0 overflow-y-auto border-t border-white/10 px-5 py-4 text-white">
    <p className="mb-3 text-xs font-semibold uppercase tracking-widest text-[#dce9bd]">Filtros das análises</p>
    <div className="grid gap-3">
      <label className="text-xs text-white/70">Até o mês<input aria-label="Até o mês das análises" type="month" max={currentMonth} value={referenceMonth} onChange={event => { if (event.target.value && event.target.value <= currentMonth) setReferenceMonth(event.target.value); }} className={field}/><span className="mt-1 block text-[11px] leading-4 text-white/60">No mês atual, os dados vão até hoje.</span></label>
      <label className="text-xs text-white/70">Período<select aria-label="Período das análises" value={months} onChange={event => setMonths(Number(event.target.value))} className={field}><option className="text-maestro-navy" value={1}>1 mês</option><option className="text-maestro-navy" value={2}>2 meses</option><option className="text-maestro-navy" value={3}>3 meses</option><option className="text-maestro-navy" value={6}>6 meses</option></select></label>
      <label className="text-xs text-white/70">Departamento<select aria-label="Departamento das análises" value={departmentId} onChange={event => setDepartmentId(event.target.value)} className={field}><option className="text-maestro-navy" value="">Toda a empresa</option>{departments.map(item => <option className="text-maestro-navy" key={item.id} value={item.id}>{item.nome}</option>)}</select></label>
    </div>{error && <p className="mt-2 text-xs text-amber-200">Não foi possível carregar os departamentos.</p>}
  </div>;
}

function MobileSidebar({ items, onClose, sectionTitle, sectionDescription, analysisCompanyId, collaboratorScope, managerScope }: Omit<SidebarProps, 'isMobileOpen'>) {
  const dialogRef = useModalFocus(onClose);
  return (
    <div className="fixed inset-0 z-40 lg:hidden">
      <button type="button" aria-label="Fechar menu" className="absolute inset-0 bg-maestro-navy/45" onClick={onClose} />
      <aside ref={dialogRef} role="dialog" aria-modal="true" aria-label="Menu principal" tabIndex={-1} className="absolute inset-y-0 left-0 flex w-72 max-w-[calc(100vw-2rem)] flex-col bg-maestro-navy text-white shadow-2xl">
        <SidebarContent items={items} onClose={onClose} sectionTitle={sectionTitle} sectionDescription={sectionDescription} analysisCompanyId={analysisCompanyId} collaboratorScope={collaboratorScope} managerScope={managerScope} showClose />
      </aside>
    </div>
  );
}

export function Sidebar({ items, isMobileOpen, onClose, sectionTitle, sectionDescription, analysisCompanyId, collaboratorScope, managerScope }: SidebarProps) {
  return (
    <>
      {isMobileOpen && <MobileSidebar items={items} onClose={onClose} sectionTitle={sectionTitle} sectionDescription={sectionDescription} analysisCompanyId={analysisCompanyId} collaboratorScope={collaboratorScope} managerScope={managerScope} />}
      <aside className="hidden w-72 shrink-0 flex-col border-r border-white/25 bg-maestro-navy text-white lg:flex">
        <SidebarContent items={items} onClose={onClose} sectionTitle={sectionTitle} sectionDescription={sectionDescription} analysisCompanyId={analysisCompanyId} collaboratorScope={collaboratorScope} managerScope={managerScope} showClose={false} />
      </aside>
    </>
  );
}
