import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { LayoutDashboard } from 'lucide-react';
import { useRef, useState } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { listDepartments } from '../../services/departments';
import { currentMonth, useAnalysisFilters } from '../../store/analysisFilters';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { useManagerFilters } from '../../store/managerFilters';
import { Sidebar } from './Sidebar';

vi.mock('../../services/departments', () => ({ listDepartments: vi.fn() }));

function SidebarHarness() {
  const [open, setOpen] = useState(false);
  const triggerRef = useRef<HTMLButtonElement>(null);
  return (
    <MemoryRouter>
      <button ref={triggerRef} type="button" onClick={() => setOpen(true)}>Abrir navegação</button>
      <Sidebar
        items={[{ label: 'Visão geral', icon: LayoutDashboard, to: '/admin/inicio' }]}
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
          { label: 'Visão geral', icon: LayoutDashboard, to: '/admin/inicio' },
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
  it('mantém o filtro entre páginas do gestor e limpa ao trocar de conta', async () => {
    useManagerFilters.getState().clear();
    const items = [
      { label: 'Painel do departamento', icon: LayoutDashboard, to: '/gestor/dashboard' },
      { label: 'Meu uso', icon: LayoutDashboard, to: '/gestor/meu-uso' },
    ];
    const { rerender } = render(<MemoryRouter><Sidebar items={items} managerScope="C01:GESTOR-1" isMobileOpen={false} onClose={() => undefined} /></MemoryRouter>);
    fireEvent.change(screen.getByLabelText('Até o mês do gestor'), { target: { value: '2026-04' } });
    fireEvent.change(screen.getByLabelText('Período do gestor'), { target: { value: '6' } });
    fireEvent.click(screen.getByRole('link', { name: 'Meu uso' }));
    expect(useManagerFilters.getState()).toMatchObject({ referenceMonth: '2026-04', months: 6 });
    rerender(<MemoryRouter><Sidebar items={items} managerScope="C01:GESTOR-2" isMobileOpen={false} onClose={() => undefined} /></MemoryRouter>);
    await waitFor(() => expect(screen.getByLabelText('Período do gestor')).toHaveValue('3'));
    expect(screen.getByLabelText('Até o mês do gestor')).not.toHaveValue('2026-04');
  });
  it('mantém o período entre páginas do colaborador e limpa ao trocar de conta', async () => {
    useCollaboratorFilters.getState().clear();
    const items = [
      { label: 'Meu painel', icon: LayoutDashboard, to: '/colaborador/dashboard' },
      { label: 'Detalhes de uso', icon: LayoutDashboard, to: '/colaborador/detalhes-de-uso' },
    ];
    const { rerender } = render(<MemoryRouter><Sidebar items={items} collaboratorScope="C01:USER-1" isMobileOpen={false} onClose={() => undefined} /></MemoryRouter>);
    fireEvent.change(screen.getByLabelText('Até o mês do meu uso'), { target: { value: '2026-04' } });
    fireEvent.change(screen.getByLabelText('Período do meu uso'), { target: { value: '6' } });
    fireEvent.click(screen.getByRole('link', { name: 'Detalhes de uso' }));
    expect(useCollaboratorFilters.getState()).toMatchObject({ referenceMonth: '2026-04', months: 6 });
    rerender(<MemoryRouter><Sidebar items={items} collaboratorScope="C01:USER-2" isMobileOpen={false} onClose={() => undefined} /></MemoryRouter>);
    await waitFor(() => expect(screen.getByLabelText('Período do meu uso')).toHaveValue('2'));
    expect(screen.getByLabelText('Até o mês do meu uso')).not.toHaveValue('2026-04');
  });
  it('mantém os filtros compartilhados ao navegar pelas análises', async () => {
    useAnalysisFilters.getState().clear();
    vi.mocked(listDepartments).mockResolvedValue({ itens: [{ id: 'DEP-1', nome: 'Dados e Analytics', empresaId: 'C01', empresaNome: 'NexoCode', gerenteId: null, gerenteNome: null, gerenteEmail: null, colaboradoresAtivos: 3, ativo: true }], total: 1, pagina: 0, tamanho: 100, totalPaginas: 1 });
    const items = [
      { label: 'Dashboard', icon: LayoutDashboard, to: '/admin/dashboard' },
      { label: 'Métricas', icon: LayoutDashboard, to: '/admin/metricas' },
    ];
    const { rerender } = render(<MemoryRouter initialEntries={['/admin/dashboard']}><Sidebar items={items} sectionTitle="Análises" analysisCompanyId="C01" isMobileOpen={false} onClose={() => undefined}/></MemoryRouter>);
    const department = screen.getByLabelText('Departamento das análises');
    await waitFor(() => expect(within(department).getByRole('option', { name: 'Dados e Analytics' })).toBeInTheDocument());
    fireEvent.change(screen.getByLabelText('Até o mês das análises'), { target: { value: '2026-04' } });
    fireEvent.change(screen.getByLabelText('Período das análises'), { target: { value: '3' } });
    fireEvent.change(department, { target: { value: 'DEP-1' } });
    fireEvent.click(screen.getByRole('link', { name: 'Métricas' }));
    expect(useAnalysisFilters.getState()).toMatchObject({ referenceMonth: '2026-04', months: 3, departmentId: 'DEP-1' });
    rerender(<MemoryRouter initialEntries={['/admin/metricas']}><Sidebar items={items} sectionTitle="Análises" analysisCompanyId="C01" isMobileOpen={false} onClose={() => undefined}/></MemoryRouter>);
    expect(screen.getByLabelText('Até o mês das análises')).toHaveValue('2026-04');
    expect(screen.getByLabelText('Período das análises')).toHaveValue('3');
    expect(screen.getByLabelText('Departamento das análises')).toHaveValue('DEP-1');
  });
  it('permite consultar o mês atual nas análises e explica que os dados são parciais', () => {
    useAnalysisFilters.getState().clear();
    render(<MemoryRouter><Sidebar items={[{ label: 'Dashboard', icon: LayoutDashboard, to: '/admin/dashboard' }]} sectionTitle="Análises" analysisCompanyId="C01" isMobileOpen={false} onClose={() => undefined}/></MemoryRouter>);
    const month = screen.getByLabelText('Até o mês das análises');
    expect(month).toHaveAttribute('max', currentMonth);
    fireEvent.change(month, { target: { value: currentMonth } });
    expect(useAnalysisFilters.getState().referenceMonth).toBe(currentMonth);
    expect(screen.getByText('No mês atual, os dados vão até hoje.')).toBeInTheDocument();
  });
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
    expect(screen.getByTestId('current-path')).toHaveTextContent('/admin/inicio');
  });
});
