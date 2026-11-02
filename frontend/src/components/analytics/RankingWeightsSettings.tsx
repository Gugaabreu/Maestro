import { useEffect, useState } from 'react';
import { CircleAlert, LoaderCircle, Save, SlidersHorizontal } from 'lucide-react';
import { ApiError } from '../../services/api';
import { getRankingWeights, saveRankingWeights, type RankingWeightsRequest } from '../../services/ranking';

const metricOptions = [
  { key: 'met03', name: 'Tokens por chamada', direction: 'Menor é melhor.' },
  { key: 'met04', name: 'Taxa de sucesso', direction: 'Maior é melhor.' },
  { key: 'met09', name: 'Uso fora de política', direction: 'Menor é melhor.' },
] as const;

function errorMessage(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Sua sessão expirou ou não foi reconhecida. Saia e entre novamente para carregar os pesos.';
    if (error.status === 403) return 'Sua conta não tem permissão para consultar ou alterar os pesos. Confirme se está usando o perfil Admin da Empresa.';
    return error.message;
  }
  return error instanceof Error ? error.message : 'Não foi possível concluir a operação de pesos.';
}

export function RankingWeightsSettings() {
  const [weights, setWeights] = useState<RankingWeightsRequest>({ met03: 3, met04: 3, met09: 3 });
  const [configured, setConfigured] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    getRankingWeights(controller.signal).then((result) => {
      setWeights({ met03: result.met03, met04: result.met04, met09: result.met09 });
      setConfigured(result.configurado);
    }).catch((caught: unknown) => {
      if (!controller.signal.aborted) {
        setLoadFailed(true);
        setError(errorMessage(caught));
      }
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, []);

  async function save() {
    setSaving(true);
    setError('');
    setSuccess('');
    try {
      const result = await saveRankingWeights(weights);
      setWeights({ met03: result.met03, met04: result.met04, met09: result.met09 });
      setConfigured(result.configurado);
      setSuccess('Pesos salvos. Os próximos rankings da empresa usarão esta configuração.');
    } catch (caught) {
      setError(`Não foi possível salvar os pesos: ${errorMessage(caught)}`);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section aria-labelledby="ranking-weights-title" className="rounded-2xl bg-white p-5 sm:p-7">
      <div className="mb-5 flex items-center gap-3"><span className="flex h-9 w-9 items-center justify-center rounded-lg bg-maestro-teal/10 text-maestro-teal"><SlidersHorizontal size={18} aria-hidden="true" /></span><div><h2 id="ranking-weights-title" className="font-poppins text-base font-semibold text-maestro-navy">Qual é a prioridade da sua empresa?</h2><p className="mt-1 text-xs text-slate-500">Defina quais métricas têm mais relevância no Top de cada departamento.</p></div></div>
      {error && <p role="alert" className="mb-4 flex items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800"><CircleAlert size={17} />{error}</p>}
      {success && <p role="status" className="mb-4 rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">{success}</p>}
      {loading ? <div role="status" className="flex items-center gap-2 py-4 text-sm text-slate-500"><LoaderCircle size={17} className="animate-spin" />Carregando configuração…</div> : <>
        <div className="mb-6 rounded-xl bg-maestro-navy p-5 text-white"><p className="text-sm leading-6 text-emerald-50">Escolha de 1 a 5 para cada métrica. Quanto maior o peso, maior sua influência relativa no ranking.</p></div>
        <div className="grid gap-4 md:grid-cols-3">
          {metricOptions.map((metric) => <label key={metric.key} className="rounded-xl bg-[#f2f2f1] p-5 text-sm font-semibold text-maestro-navy">{metric.name}<span className="mt-2 block text-xs font-normal text-slate-500">{metric.direction}</span><span className="mt-5 block text-xs font-normal text-slate-500">Peso · 1 a 5</span><select aria-label={`Peso ${metric.name}`} value={weights[metric.key]} onChange={(event) => setWeights((current) => ({ ...current, [metric.key]: Number(event.target.value) }))} className="mt-2 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" disabled={saving || loadFailed}>{[1, 2, 3, 4, 5].map((value) => <option key={value} value={value}>{value}</option>)}</select></label>)}
        </div>
        {loadFailed && <p className="mt-4 text-sm text-slate-600">Os controles foram desativados para evitar salvar os pesos padrão sem confirmar a configuração atual. Atualize a página após corrigir a autenticação ou a permissão.</p>}
        <div className="mt-5 flex justify-end"><button type="button" onClick={() => void save()} disabled={saving || loadFailed} className="inline-flex min-h-11 items-center gap-2 rounded-lg bg-maestro-navy px-5 text-sm font-semibold text-white disabled:opacity-50">{saving ? <LoaderCircle size={16} className="animate-spin" /> : <Save size={16} />}Salvar pesos</button></div>
      </>}
    </section>
  );
}
