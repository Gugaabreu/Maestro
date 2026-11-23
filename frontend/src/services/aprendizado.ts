import { apiRequest } from './api';

const base = '/api/bff/aprendizado/ofertas';

export type ContextoAprendizado =
  | { tela: 'PAINEL_COLABORADOR' | 'PAINEL_ADMIN'; from?: never; to?: never }
  | { tela: 'PAINEL_GESTOR'; from: string; to: string };

export type PassoLicao = 'TEORIA' | 'CONCEITO' | 'PRATICA' | 'DESAFIO';

type EstadoOferta = 'OFERECIDA' | 'INICIADA' | 'CONCLUIDA' | 'DISPENSADA' | 'EXPIRADA';

export interface ItemCatalogo {
  codigoTecnica: string;
  titulo: string;
}

export interface OfertaAprendizado extends ItemCatalogo {
  ofertaId: string;
  estado: EstadoOferta;
  tentativasRestantes: number;
}

export interface OfertasAprendizado {
  ofertas: OfertaAprendizado[];
  catalogo: ItemCatalogo[];
}

export interface LicaoAprendizado extends OfertaAprendizado {
  teoria: string;
  conceito: string;
  pratica: string;
  enunciadoDesafio: string;
  passosVistos: PassoLicao[];
  duracaoAlvoSegundos: number;
  origem: 'CURADA' | 'GERADA';
  trechoPoliticaEmpresa?: string | null;
}

export interface AvaliacaoDesafio {
  resultado: 'APROVADO' | 'NAO_APROVADO';
  criteriosAtendidos: string[];
  criteriosNaoAtendidos: string[];
  feedback: string[];
  tentativasRestantes: number;
}

function ofertaPath(ofertaId: string) {
  return base + '/' + encodeURIComponent(ofertaId);
}

export function listarOfertas(signal?: AbortSignal) {
  return apiRequest<OfertasAprendizado>(base, { signal, cache: 'no-store' });
}

export function efetivarOfertasContextuais(contexto: ContextoAprendizado, signal?: AbortSignal) {
  return apiRequest<OfertasAprendizado>(base + '/contextuais', {
    method: 'POST',
    body: JSON.stringify(contexto),
    signal,
  });
}

export function pedirLicao(codigoTecnica: string, signal?: AbortSignal) {
  return apiRequest<OfertaAprendizado>(base + '/pedidos', {
    method: 'POST',
    body: JSON.stringify({ codigoTecnica }),
    signal,
  });
}

export function consultarLicao(ofertaId: string, signal?: AbortSignal) {
  return apiRequest<LicaoAprendizado>(ofertaPath(ofertaId), { signal, cache: 'no-store' });
}

export function registrarPasso(ofertaId: string, passo: PassoLicao, signal?: AbortSignal) {
  return apiRequest<void>(ofertaPath(ofertaId) + '/passos/' + passo, { method: 'POST', signal });
}

export function dispensarOferta(ofertaId: string, signal?: AbortSignal) {
  return apiRequest<void>(ofertaPath(ofertaId) + '/dispensa', { method: 'POST', signal });
}

export function submeterDesafio(ofertaId: string, texto: string, chave: string, signal?: AbortSignal) {
  return apiRequest<AvaliacaoDesafio>(ofertaPath(ofertaId) + '/desafio', {
    method: 'POST',
    headers: { 'Idempotency-Key': chave },
    body: JSON.stringify({ texto }),
    signal,
  });
}

export function avaliarUtilidade(ofertaId: string, nota: number, signal?: AbortSignal) {
  return apiRequest<void>(ofertaPath(ofertaId) + '/utilidade', {
    method: 'POST',
    body: JSON.stringify({ nota }),
    signal,
  });
}
