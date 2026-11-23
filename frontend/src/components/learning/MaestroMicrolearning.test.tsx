import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as aprendizado from '../../services/aprendizado';
import { MaestroMicrolearning } from './MaestroMicrolearning';

vi.mock('../../services/aprendizado');

const caminhoCatalogo = '/colaborador/aprendizado';

const oferta: aprendizado.OfertaAprendizado = {
  ofertaId: '00000000-0000-4000-8000-000000000001',
  codigoTecnica: 'ML-P01',
  titulo: 'Pratique com dados fictícios',
  estado: 'OFERECIDA',
  tentativasRestantes: 3,
};

const detalhe: aprendizado.LicaoAprendizado = {
  ...oferta,
  teoria: 'Use exemplos fictícios.',
  conceito: 'Marcadores substituem os dados.',
  pratica: 'Experimente com [CLIENTE_FICTICIO].',
  enunciadoDesafio: 'Escreva um exemplo fictício.',
  passosVistos: [],
  duracaoAlvoSegundos: 210,
  origem: 'GERADA',
};

function painel(...ofertas: aprendizado.OfertaAprendizado[]): aprendizado.OfertasAprendizado {
  return { ofertas, catalogo: [{ codigoTecnica: oferta.codigoTecnica, titulo: oferta.titulo }] };
}

function renderizarMascote() {
  return render(
    <MemoryRouter>
      <h1>Painel do colaborador</h1>
      <MaestroMicrolearning tela="PAINEL_COLABORADOR" caminhoCatalogo={caminhoCatalogo} />
    </MemoryRouter>,
  );
}

function abrirBalao() {
  const mascote = screen.getByRole('button', { name: 'Aprender com o Maestro' });
  mascote.focus();
  fireEvent.click(mascote);
  return mascote;
}

describe('Mascote do microlearning', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel(oferta));
    vi.mocked(aprendizado.listarOfertas).mockResolvedValue(painel(oferta));
    vi.mocked(aprendizado.consultarLicao).mockResolvedValue(detalhe);
    vi.mocked(aprendizado.registrarPasso).mockResolvedValue(undefined);
    vi.mocked(aprendizado.dispensarOferta).mockResolvedValue(undefined);
  });

  it('oferece acesso ao catálogo quando o servidor não retorna uma oferta contextual', async () => {
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel());
    renderizarMascote();
    abrirBalao();

    expect(await screen.findByRole('link', { name: 'Ver catálogo e histórico' })).toHaveAttribute('href', caminhoCatalogo);
    expect(await screen.findByText('Nenhuma sugestão para este painel agora.')).toBeInTheDocument();
    expect(screen.queryByText('Lição disponível')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Entender' })).not.toBeInTheDocument();
  });

  it('fecha o balão pelo teclado sem dispensar a oferta', async () => {
    renderizarMascote();
    const mascote = abrirBalao();
    await screen.findByRole('button', { name: 'Entender' });
    const catalogo = screen.getByRole('link', { name: 'Ver catálogo e histórico' });
    catalogo.focus();

    fireEvent.keyDown(catalogo, { key: 'Escape' });

    expect(screen.queryByRole('link', { name: 'Ver catálogo e histórico' })).not.toBeInTheDocument();
    expect(mascote).toHaveFocus();
    expect(aprendizado.dispensarOferta).not.toHaveBeenCalled();
    expect(screen.getByText('Lição disponível')).toBeInTheDocument();
  });

  it('inicia a teoria somente ao aceitar e restaura o foco ao fechar a lição', async () => {
    renderizarMascote();
    expect(await screen.findByText('Lição disponível')).toBeInTheDocument();
    const mascote = abrirBalao();

    expect(aprendizado.consultarLicao).not.toHaveBeenCalled();
    expect(aprendizado.registrarPasso).not.toHaveBeenCalled();
    fireEvent.click(await screen.findByRole('button', { name: 'Entender' }));

    const modal = await screen.findByRole('dialog', { name: oferta.titulo });
    expect(within(modal).getByRole('heading', { name: 'Teoria' })).toBeInTheDocument();
    expect(within(modal).getByRole('button', { name: 'Fechar lição' })).toBeInTheDocument();
    expect(aprendizado.consultarLicao).toHaveBeenCalledWith(oferta.ofertaId, expect.any(AbortSignal));
    expect(aprendizado.registrarPasso).toHaveBeenCalledWith(oferta.ofertaId, 'TEORIA', expect.any(AbortSignal));

    fireEvent.keyDown(modal, { key: 'Escape' });

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(mascote).toHaveFocus();
    expect(aprendizado.dispensarOferta).not.toHaveBeenCalled();
    await waitFor(() => expect(aprendizado.listarOfertas).toHaveBeenCalled());
  });


  it('preserva a lição aberta enquanto o progresso está sendo gravado', async () => {
    let concluirGravacao!: () => void;
    vi.mocked(aprendizado.registrarPasso)
      .mockResolvedValueOnce(undefined)
      .mockImplementationOnce(() => new Promise(resolve => { concluirGravacao = resolve; }));

    renderizarMascote();
    abrirBalao();
    fireEvent.click(await screen.findByRole('button', { name: 'Entender' }));
    const modal = await screen.findByRole('dialog', { name: oferta.titulo });

    fireEvent.click(within(modal).getByRole('button', { name: 'Próxima etapa' }));
    fireEvent.keyDown(modal, { key: 'Escape' });

    expect(modal).toBeInTheDocument();
    expect(within(modal).getByRole('button', { name: 'Fechar lição' })).toBeDisabled();
    await act(async () => concluirGravacao());
    expect(within(modal).getByRole('heading', { name: 'Conceito' })).toBeInTheDocument();

    fireEvent.keyDown(modal, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('retoma o progresso informado pelo servidor sem registrar a teoria outra vez', async () => {
    const emAndamento: aprendizado.OfertaAprendizado = { ...oferta, estado: 'INICIADA' };
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel(emAndamento));
    vi.mocked(aprendizado.consultarLicao).mockResolvedValue({
      ...detalhe, estado: 'INICIADA', passosVistos: ['TEORIA', 'CONCEITO'],
    });
    renderizarMascote();
    abrirBalao();

    fireEvent.click(await screen.findByRole('button', { name: 'Retomar lição' }));

    const modal = await screen.findByRole('dialog', { name: oferta.titulo });
    expect(within(modal).getByRole('heading', { name: 'Conceito' })).toBeInTheDocument();
    expect(aprendizado.registrarPasso).not.toHaveBeenCalled();
  });

  it('deixa uma oferta concluída no histórico sem anunciar nova lição', async () => {
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel({ ...oferta, estado: 'CONCLUIDA' }));
    renderizarMascote();
    abrirBalao();

    expect(await screen.findByRole('link', { name: 'Ver catálogo e histórico' })).toBeInTheDocument();
    expect(await screen.findByText('Nenhuma sugestão para este painel agora.')).toBeInTheDocument();
    expect(screen.queryByText('Lição disponível')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Retomar lição' })).not.toBeInTheDocument();
  });

  it('permite recuperar a oferta após falha no carregamento', async () => {
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockRejectedValueOnce(new Error('Falha de rede'));
    renderizarMascote();
    abrirBalao();

    expect(screen.getByRole('heading', { name: 'Painel do colaborador' })).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: 'Tentar novamente' }));

    expect(await screen.findByText('Lição disponível')).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Entender' })).toBeInTheDocument();
  });

  it('confirma a dispensa com o servidor e respeita o estado ao voltar ao painel', async () => {
    const dispensada: aprendizado.OfertaAprendizado = { ...oferta, estado: 'DISPENSADA' };
    vi.mocked(aprendizado.listarOfertas).mockResolvedValue(painel(dispensada));
    const primeiraNavegacao = renderizarMascote();
    abrirBalao();

    fireEvent.click(await screen.findByRole('button', { name: 'Agora não' }));

    await waitFor(() => expect(aprendizado.dispensarOferta).toHaveBeenCalledWith(oferta.ofertaId, expect.any(AbortSignal)));
    await waitFor(() => expect(screen.queryByText('Lição disponível')).not.toBeInTheDocument());

    primeiraNavegacao.unmount();
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel(dispensada));
    renderizarMascote();
    abrirBalao();

    expect(await screen.findByRole('link', { name: 'Ver catálogo e histórico' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Entender' })).not.toBeInTheDocument();
  });

  it('reconsulta o contexto do gestor sem cancelar uma dispensa em andamento', async () => {
    let confirmarDispensa!: () => void;
    vi.mocked(aprendizado.dispensarOferta).mockImplementationOnce(() => new Promise(resolve => { confirmarDispensa = resolve; }));
    vi.mocked(aprendizado.listarOfertas).mockResolvedValue(painel());
    const primeiraJanela = { from: '2026-08-01', to: '2026-10-01' };
    const novaJanela = { from: '2026-09-01', to: '2026-11-01' };
    const { rerender } = render(<MaestroMicrolearning tela="PAINEL_GESTOR" {...primeiraJanela} />);
    abrirBalao();
    fireEvent.click(await screen.findByRole('button', { name: 'Agora não' }));

    const [, sinal] = vi.mocked(aprendizado.dispensarOferta).mock.calls[0];
    rerender(<MaestroMicrolearning tela="PAINEL_GESTOR" {...novaJanela} />);
    await waitFor(() => expect(aprendizado.efetivarOfertasContextuais).toHaveBeenLastCalledWith(
      { tela: 'PAINEL_GESTOR', ...novaJanela }, expect.any(AbortSignal),
    ));
    expect(sinal?.aborted).toBe(false);

    await act(async () => confirmarDispensa());
    await waitFor(() => expect(screen.queryByText('Lição disponível')).not.toBeInTheDocument());
  });

  it('usa a imagem do Batuta com texto alternativo e dimensões fixas', () => {
    renderizarMascote();

    const imagem = screen.getByRole('img', { name: 'Batuta, mascote do Maestro' });
    expect(imagem).toHaveAttribute('src', '/maestro/batuta-microlearning.webp');
    expect(imagem).toHaveAttribute('width', '48');
    expect(imagem).toHaveAttribute('height', '48');
  });

  it('ocupa a largura do painel estreito sem estourar o conteúdo', async () => {
    vi.mocked(aprendizado.efetivarOfertasContextuais).mockResolvedValue(painel());
    renderizarMascote();

    const secao = screen.getByRole('region', { name: 'Aprendizado com o Maestro' });
    expect(secao).toHaveClass('w-full');
    expect(secao).toHaveClass('sm:w-fit');

    abrirBalao();
    const vazio = await screen.findByText('Nenhuma sugestão para este painel agora.');
    expect(vazio.parentElement).toHaveClass('w-full');
    expect(vazio.parentElement).toHaveClass('min-w-0');
  });

  it('não grava lições nem preferências no armazenamento do navegador', async () => {
    const gravar = vi.spyOn(Storage.prototype, 'setItem');
    renderizarMascote();
    abrirBalao();
    fireEvent.click(await screen.findByRole('button', { name: 'Entender' }));
    const modal = await screen.findByRole('dialog', { name: oferta.titulo });

    fireEvent.keyDown(modal, { key: 'Escape' });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

    expect(gravar).not.toHaveBeenCalled();
    gravar.mockRestore();
  });

  it('mantém a oferta disponível quando a dispensa falha', async () => {
    vi.mocked(aprendizado.dispensarOferta).mockRejectedValueOnce(new Error('Falha de rede'));
    renderizarMascote();
    abrirBalao();

    fireEvent.click(await screen.findByRole('button', { name: 'Agora não' }));

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.getByText('Lição disponível')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Agora não' })).toBeEnabled();
  });
});
