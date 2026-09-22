import { fireEvent, render, screen, within } from '@testing-library/react';
import { LayoutDashboard } from 'lucide-react';
import { useRef, useState } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { Sidebar } from './Sidebar';

function SidebarHarness() {
  const [open, setOpen] = useState(false);
  const triggerRef = useRef<HTMLButtonElement>(null);
  return (
    <MemoryRouter>
      <button ref={triggerRef} type="button" onClick={() => setOpen(true)}>Abrir navegação</button>
      <Sidebar
        items={[{ label: 'Visão geral', icon: LayoutDashboard, to: '/admin/dashboard' }]}
        isMobileOpen={open}
        onClose={() => setOpen(false)}
      />
    </MemoryRouter>
  );
}

function NavigationHarness() {
  const location = useLocation();
  return (
    <>
      <Sidebar
        items={[
          { label: 'Visão geral', icon: LayoutDashboard, to: '/admin/dashboard' },
          { label: 'Pessoas e acessos', icon: LayoutDashboard, to: '/admin/pessoas' },
          { label: 'Em breve', icon: LayoutDashboard, disabled: true },
        ]}
        isMobileOpen={false}
        onClose={() => undefined}
      />
      <output data-testid="current-path">{location.pathname}</output>
    </>
  );
}

describe('Sidebar mobile', () => {
  it('remove o drawer fechado da árvore e restaura o foco ao fechar com Escape', () => {
    render(<SidebarHarness />);
    const trigger = screen.getByRole('button', { name: 'Abrir navegação' });

    expect(screen.queryByRole('dialog', { name: 'Menu principal' })).not.toBeInTheDocument();
    trigger.focus();
    fireEvent.click(trigger);

    const dialog = screen.getByRole('dialog', { name: 'Menu principal' });
    expect(dialog).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Fechar menu' })).toHaveFocus();

    fireEvent.keyDown(document, { key: 'Escape' });

    expect(screen.queryByRole('dialog', { name: 'Menu principal' })).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
  });

  it('destaca a tela atual e atualiza a navegação ao selecionar um item disponível', () => {
    render(<MemoryRouter initialEntries={['/admin/pessoas']}><NavigationHarness /></MemoryRouter>);

    const dashboardLink = screen.getByRole('link', { name: 'Visão geral' });
    expect(screen.getByRole('link', { name: 'Pessoas e acessos' })).toHaveClass('border-maestro-orange');
    expect(screen.getByText('Em breve')).toHaveAttribute('aria-disabled', 'true');

    fireEvent.click(dashboardLink);
    expect(screen.getByTestId('current-path')).toHaveTextContent('/admin/dashboard');
  });
});
