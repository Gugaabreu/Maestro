import { useEffect, useState } from 'react';
import { consultarCatalogoEficacia, type CatalogoEficacia, type MedidaEficacia, type VariacaoEficacia } from '../../services/aprendizado';

function medida(item: MedidaEficacia, sufixo = '') {
  return item.suprimida ? 'Suprimida (grupo menor que 5)' : `${item.valor}${sufixo} (n=${item.denominador})`;
}

function variacao(item: VariacaoEficacia) {
  return item.suprimida ? 'Sem evidência (grupo menor que 5 ou janela incomparável)'
    : `${item.valorAnterior} → ${item.valorPosterior} (${item.variacaoPercentual == null ? 'base zero' : `${item.variacaoPercentual}%`}, n=${item.denominador})`;
}

const rotulo = { AJUDOU: 'Ajudou', SEM_EVIDENCIA: 'Sem evidência', NAO_AJUDOU: 'Não ajudou' } as const;
const papel = { MANAGER: 'Gestor', TENANT_ADMIN: 'Administrador', COLLABORATOR: 'Colaborador' } as const;
const origem = { CURADA: 'Curada', GERADA: 'Gerada' } as const;

export function LearningEfficacyCatalog({ inicio, fim }: { inicio: string; fim: string }) {
  const [dados, setDados] = useState<CatalogoEficacia>();
  const [erro, setErro] = useState(false);
  const [tentativa, setTentativa] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    setErro(false);
    setDados(undefined);
    consultarCatalogoEficacia(inicio, fim, controller.signal).then(resultado => {
      setErro(false);
      setDados(resultado);
    }).catch(() => {
      if (!controller.signal.aborted) setErro(true);
    });
    return () => controller.abort();
  }, [inicio, fim, tentativa]);
  if (erro) return <div role="alert" className="mt-6 flex flex-wrap items-center gap-3 rounded-xl border border-rose-200 bg-white p-4 text-sm text-rose-800"><span>Não foi possível carregar a eficácia das lições.</span><button type="button" className="rounded-lg bg-[#003b37] px-3 py-2 font-semibold text-white" onClick={() => setTentativa(valor => valor + 1)}>Tentar novamente</button></div>;
  if (!dados) return <p role="status" className="mt-6 text-sm text-slate-600">Carregando catálogo de eficácia…</p>;
  return <section aria-labelledby="eficacia-licoes" className="mt-6 rounded-2xl bg-white p-5 shadow-sm sm:p-6">
    <h2 id="eficacia-licoes" className="font-poppins text-xl font-semibold text-maestro-navy">O que funcionou</h2>
    <p className="mt-2 text-sm text-slate-600">Período: {dados.inicio} até {dados.fim} (fim exclusivo) · Escopo: {dados.escopo === 'EMPRESA' ? 'empresa' : 'departamento'} · Amostra mínima: {dados.amostraMinima}.</p>
    <p className="mt-1 text-xs text-slate-500">{dados.ressalvaCausalidade}</p>
    {!dados.licoes.length ? <p className="mt-4 text-sm text-slate-600">Sem sinais no período selecionado.</p> : <ul className="mt-4 space-y-4">{dados.licoes.map(item =>
      <li key={`${item.licaoId}-${item.demonstracao ? 'demo' : 'real'}`} className="rounded-xl border border-slate-200 p-4">
        <div className="flex flex-wrap items-start justify-between gap-2"><div><h3 className="font-semibold text-maestro-navy">{item.titulo}</h3><p className="text-xs text-slate-500">{item.codigo} · versão {item.versao} · {papel[item.papel]} · {origem[item.origem]}</p>{item.demonstracao && <p className="mt-1 inline-flex rounded-full bg-amber-100 px-2 py-1 text-xs font-semibold text-amber-900">Dados sintéticos de demonstração</p>}</div><strong className="rounded-full bg-[#dce9bd] px-3 py-1 text-sm text-maestro-navy">{rotulo[item.classificacao]}</strong></div>
        <dl className="mt-3 grid gap-3 text-sm sm:grid-cols-2 lg:grid-cols-4">
          <div><dt className="font-semibold">Alcance</dt><dd>{item.alcance.suprimida ? 'Contagens suprimidas (grupo menor que 5)' : `${item.alcance.oferecidas} oferecidas · ${item.alcance.iniciadas} iniciadas · ${item.alcance.concluidas} concluídas (n=${item.alcance.denominador})`}</dd></div>
          <div><dt className="font-semibold">Utilidade</dt><dd>{medida(item.utilidade, '/5')}</dd><dd className="mt-1 text-xs text-slate-500">{item.utilidade.significado}</dd></div>
          <div><dt className="font-semibold">Desafio</dt><dd>{medida(item.desafio, '%')}</dd><dd className="mt-1 text-xs text-slate-500">{item.desafio.significado}</dd></div>
          <div><dt className="font-semibold">Variações observadas</dt><dd>Sucesso: {variacao(item.taxaSucesso)}<span className="mt-1 block text-xs text-slate-500">{item.taxaSucesso.significado}</span>Tokens/chamada: {variacao(item.tokensPorChamada)}<span className="mt-1 block text-xs text-slate-500">{item.tokensPorChamada.significado}</span></dd></div>
        </dl>
        <p className="mt-3 text-sm"><strong>Evidência observada:</strong> {item.evidencia}</p><p className="mt-1 text-sm"><strong>Recomendação:</strong> {item.recomendacao}</p>
      </li>)}</ul>}
  </section>;
}
