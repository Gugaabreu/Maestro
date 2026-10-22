/** Cabeçalho autenticado com contexto da empresa e menu do usuário. */
import { ChevronDown, LogOut, Menu, UserRound } from 'lucide-react';
import { type RefObject, useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import type { AuthenticatedUser } from '../../types/auth';
import { getInitials, roleLabel } from '../../types/auth';
import type { AdminNavigationSection, AdminNavigationSectionId } from './navigation';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';

interface HeaderProps {
  user: AuthenticatedUser;
  menuButtonRef?: RefObject<HTMLButtonElement | null>;
  onOpenMenu: () => void;
  onLogout: () => void;
  sectionTabs?: AdminNavigationSection[];
  activeSectionId?: AdminNavigationSectionId;
  onSectionChange?: (section: AdminNavigationSection) => void;
}

export function Header({
  user, menuButtonRef, onOpenMenu, onLogout, sectionTabs, activeSectionId, onSectionChange,
}: HeaderProps) {
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const profileMenuRef = useRef<HTMLDivElement>(null);
  const location = useLocation();
  const selectedPlatformCompany = usePlatformCompanyStore((state) => state.selectedCompany);
  const isPlatformAdmin = user.accessRole === 'PLATFORM_ADMIN';
  const contextCompany = isPlatformAdmin ? selectedPlatformCompany : user.company;
  const contextLabel = isPlatformAdmin
    ? contextCompany ? 'EMPRESA EM CONTEXTO' : 'PLATAFORMA'
    : user.company ? 'EMPRESA' : 'PLATAFORMA';
  const contextName = isPlatformAdmin
    ? contextCompany?.name ?? 'Selecione uma empresa em Análises'
    : user.company?.name ?? 'Administração global';

  useEffect(() => setProfileMenuOpen(false), [location.pathname]);

  useEffect(() => {
    function closeOnOutsideClick(event: MouseEvent) {
      if (!profileMenuRef.current?.contains(event.target as Node)) setProfileMenuOpen(false);
    }
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === 'Escape') setProfileMenuOpen(false);
    }
    document.addEventListener('mousedown', closeOnOutsideClick);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideClick);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, []);

  return (
    <header className="relative flex h-20 shrink-0 items-center justify-between border-b border-slate-200 bg-white px-5 sm:px-7">
      <div className="flex min-w-0 items-center gap-3 sm:gap-5">
        <button ref={menuButtonRef} type="button" aria-label="Abrir menu" className="rounded-lg p-2 text-slate-600 transition hover:bg-slate-100 hover:text-maestro-navy lg:hidden" onClick={onOpenMenu}>
          <Menu size={22} aria-hidden="true" />
        </button>
        <div className={`min-w-0 ${sectionTabs ? 'hidden lg:block' : ''}`}>
          <p className="font-inter text-[11px] font-semibold tracking-[0.08em] text-slate-400">{contextLabel}</p>
          <p className="truncate font-inter text-sm font-semibold text-maestro-navy sm:text-base">{contextName}</p>
        </div>
      </div>

      {sectionTabs && (
        <nav aria-label="Áreas do administrador" className="absolute left-1/2 flex -translate-x-1/2 items-center rounded-xl border border-slate-200 bg-slate-50 p-1">
          {sectionTabs.map((section) => {
            const selected = section.id === activeSectionId;
            return <button key={section.id} type="button" aria-current={selected ? 'page' : undefined} onClick={() => onSectionChange?.(section)} className={`rounded-lg px-3 py-2 font-inter text-xs font-semibold transition sm:px-5 sm:text-sm ${selected ? 'bg-maestro-navy text-white shadow-sm' : 'text-slate-500 hover:bg-white hover:text-maestro-navy'}`}>{section.label}</button>;
          })}
        </nav>
      )}

      <div ref={profileMenuRef} className="relative">
        <button type="button" aria-label={`Abrir menu de ${user.name}`} aria-haspopup="menu" aria-expanded={profileMenuOpen} onClick={() => setProfileMenuOpen((open) => !open)} className="flex items-center gap-2 rounded-xl p-1.5 transition hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-maestro-teal/25 sm:gap-3">
          <span className={`min-w-0 text-right ${sectionTabs ? 'hidden xl:block' : 'hidden sm:block'}`}>
            <span className="block max-w-48 truncate font-inter text-sm font-semibold text-maestro-navy">{user.name}</span>
            <span className="block font-inter text-xs text-slate-400">{roleLabel[user.role]}</span>
          </span>
          <span className="flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full bg-maestro-navy font-inter text-sm font-semibold text-white">
            {user.avatarDataUrl ? <img src={user.avatarDataUrl} alt="" className="h-full w-full object-cover" /> : getInitials(user.name)}
          </span>
          <ChevronDown className={`hidden text-slate-400 transition sm:block ${profileMenuOpen ? 'rotate-180' : ''}`} size={16} aria-hidden="true" />
        </button>

        {profileMenuOpen && (
          <div role="menu" className="absolute right-0 z-50 mt-2 w-56 overflow-hidden rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl">
            <div className="border-b border-slate-100 px-3 py-2.5 sm:hidden"><p className="truncate text-sm font-semibold text-maestro-navy">{user.name}</p><p className="text-xs text-slate-400">{roleLabel[user.role]}</p></div>
            <Link role="menuitem" to="/meu-perfil" className="flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-50 hover:text-maestro-navy"><UserRound size={18} aria-hidden="true" />Meu perfil</Link>
            <button role="menuitem" type="button" onClick={onLogout} className="flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-left text-sm font-medium text-slate-600 hover:bg-red-50 hover:text-red-600"><LogOut size={18} aria-hidden="true" />Sair</button>
          </div>
        )}
      </div>
    </header>
  );
}
