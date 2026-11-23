import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as aprendizado from '../../services/aprendizado';
import { useAuthStore } from '../../store/authStore';
import { CollaboratorLearning } from './CollaboratorLearning';

vi.mock('../../components/layout/AppShell', () => ({ AppShell: ({ children }: { children: React.ReactNode }) => <>{children}</> }));
vi.mock('../../services/aprendizado');

const resumo: aprendizado.OfertaAprendizado = {
  ofertaId: '00000000-0000-4000-8000-000000000001',
  codigoTecnica: 'ML-P01',
  titulo: 'Pratique com dados fictícios',
  estado: 'OFERECIDA',
  tentativasRestantes: 3,
};

const painel: aprendizado.OfertasAprendizado = {
  ofertas: [resumo], catalogo: [{ codigoTecnica: resumo.codigoTecnica, titulo: resumo.titulo }],
};

const detalhe: aprendizado.LicaoAprendizado = {
  ...resumo,
  teoria: 'Use exemplos fictícios.',
  conceito: 'Marcadores substituem os dados.',
  pratica: 'Experimente com [CLIENTE_FICTICIO].',
  enunciadoDesafio: 'Escreva um exemplo fictício.',
  passosVistos: [],
  duracaoAlvoSegundos: 210,
  origem: 'CURADA',
};

describe('Jornada de prática do colaborador', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    useAuthStore.setState({ token: 'access-token', initialized: true,
      user: { id: 'USER-101', name: 'Ana Pessoa', role: 'COLLABORATOR', company: { id: 'COMP-1', name: 'Empresa' } } });
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel);
    vi.mocked(aprendizado.consultarLicao).mockResolvedValue(detalhe);
    vi.mocked(aprendizado.listarOfertas).mockResolvedValue({ ofertas: [], catalogo: painel.catalogo });
    vi.mocked(aprendizado.pedirLicao).mockResolvedValue(resumo);
    vi.mocked(aprendizado.registrarPasso).mockResolvedValue(undefined);
    vi.mocked(aprendizado.dispensarOferta).mockResolvedValue(undefined);
    vi.mocked(aprendizado.avaliarUtilidade).mockResolvedValue(undefined);
  });

  async function abrirOferta(nome = /Abrir lição: Pratique com dados fictícios/) {
    render(<MemoryRouter><CollaboratorLearning /></MemoryRouter>);
    fireEvent.click(await screen.findByRole('button', { name: nome }));
    await screen.findByRole('heading', { name: 'Teoria' });
  }

  async function progredirAteDesafio() {
    await abrirOferta();
    for (const etapa of ['Conceito', 'Prática', 'Desafio']) {
      fireEvent.click(screen.getByRole('button', { name: 'Próxima etapa' }));
      expect(await screen.findByRole('heading', { name: etapa })).toHaveFocus();
    }
  }

  it('mantém todas as ações dos cartões abaixo do conteúdo', async () => {
    render(<MemoryRouter><CollaboratorLearning /></MemoryRouter>);

    const abrir = await screen.findByRole('button', { name: /Abrir lição: Pratique com dados fictícios/ });
    const pedir = screen.getByRole('button', { name: /Pedir lição: Pratique com dados fictícios/ });

    for (const botao of [abrir, pedir]) {
      expect(botao.closest('li')).toHaveClass('flex-col', 'items-start');
      expect(botao.closest('li')).not.toHaveClass('justify-between');
    }
  });

  it('registra as quatro etapas, exibe a correção por critério e salva a utilidade', async () => {
    vi.mocked(aprendizado.submeterDesafio).mockResolvedValue({
      resultado: 'APROVADO', criteriosAtendidos: ['SEM_DADO_PESSOAL'],
      criteriosNaoAtendidos: [], feedback: [], tentativasRestantes: 2,
    });
    await progredirAteDesafio();
    expect(aprendizado.efetivarOfertasContextuais).toHaveBeenCalledWith({ tela: 'PAINEL_COLABORADOR' }, expect.any(AbortSignal));
    expect(vi.mocked(aprendizado.registrarPasso).mock.calls.map(([, passo]) => passo))
      .toEqual(['TEORIA', 'CONCEITO', 'PRATICA', 'DESAFIO']);
    fireEvent.change(screen.getByLabelText('Sua resposta'), { target: { value: 'Exemplo com [CLIENTE_FICTICIO].' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar desafio' }));
    expect(await screen.findByRole('heading', { name: 'Desafio aprovado' })).toBeInTheDocument();
    expect(screen.getByText('Critérios atendidos: SEM_DADO_PESSOAL')).toBeInTheDocument();
    expect(screen.queryByLabelText('Sua resposta')).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Qual foi a utilidade desta lição?'), { target: { value: '5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Salvar nota' }));
    expect(await screen.findByText('Nota registrada.')).toBeInTheDocument();
    expect(aprendizado.avaliarUtilidade).toHaveBeenCalledWith(resumo.ofertaId, 5, expect.any(AbortSignal));
  });

  it('repete uma submissão com a mesma chave após falha e usa outra chave ao editar a resposta', async () => {
    vi.mocked(aprendizado.submeterDesafio)
      .mockRejectedValueOnce(new Error('Falha de rede'))
      .mockResolvedValueOnce({ resultado: 'NAO_APROVADO', criteriosAtendidos: [],
        criteriosNaoAtendidos: ['MARCADOR'], feedback: ['Inclua o marcador fictício.'], tentativasRestantes: 2 })
      .mockResolvedValueOnce({ resultado: 'APROVADO', criteriosAtendidos: ['MARCADOR'],
        criteriosNaoAtendidos: [], feedback: [], tentativasRestantes: 1 });

    await progredirAteDesafio();
    fireEvent.change(screen.getByLabelText('Sua resposta'), { target: { value: 'Exemplo.' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar desafio' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Tente novamente para recuperar a mesma tentativa');
    expect(screen.getByLabelText('Sua resposta')).toHaveValue('Exemplo.');
    fireEvent.click(screen.getByRole('button', { name: 'Enviar desafio' }));
    expect(await screen.findByText('Inclua o marcador fictício.')).toBeInTheDocument();
    expect(screen.getByLabelText('Sua resposta')).toHaveValue('');
    fireEvent.change(screen.getByLabelText('Sua resposta'), { target: { value: 'Exemplo com [CLIENTE_FICTICIO].' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar nova tentativa' }));
    await screen.findByRole('heading', { name: 'Desafio aprovado' });

    const chaves = vi.mocked(aprendizado.submeterDesafio).mock.calls.map(([, , chave]) => chave);
    expect(chaves[0]).toBeTruthy();
    expect(chaves[1]).toBe(chaves[0]);
    expect(chaves[2]).not.toBe(chaves[1]);
  });

  it('pede uma lição do catálogo e retorna à lista após dispensar', async () => {
    await abrirOferta(/Pedir lição: Pratique com dados fictícios/);
    expect(aprendizado.pedirLicao).toHaveBeenCalledWith('ML-P01', expect.any(AbortSignal));
    fireEvent.click(screen.getByRole('button', { name: 'Dispensar lição' }));
    expect(await screen.findByText('Lição dispensada.')).toBeInTheDocument();
    expect(await screen.findByText('Nenhuma lição em andamento.')).toBeInTheDocument();
    expect(aprendizado.dispensarOferta).toHaveBeenCalledWith(resumo.ofertaId, expect.any(AbortSignal));
  });

  it('trata a indisponibilidade inicial e tenta carregar novamente', async () => {
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockRejectedValueOnce(new Error('Indisponível'));
    render(<MemoryRouter><CollaboratorLearning /></MemoryRouter>);
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar as lições.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(await screen.findByRole('button', { name: /Abrir lição: Pratique com dados fictícios/ })).toBeInTheDocument();
  });
});
