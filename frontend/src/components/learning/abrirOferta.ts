import { consultarLicao, registrarPasso, type LicaoAprendizado } from '../../services/aprendizado';

export async function abrirOferta(ofertaId: string, signal: AbortSignal): Promise<LicaoAprendizado> {
  const detalhe = await consultarLicao(ofertaId, signal);
  signal.throwIfAborted();

  if (detalhe.estado !== 'OFERECIDA') return detalhe;

  await registrarPasso(ofertaId, 'TEORIA', signal);
  signal.throwIfAborted();
  return { ...detalhe, estado: 'INICIADA', passosVistos: ['TEORIA'] };
}

