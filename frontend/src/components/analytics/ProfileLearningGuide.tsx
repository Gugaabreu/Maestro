import { useEffect, useState } from 'react';
import { ArrowRight, BookOpen, RefreshCw } from 'lucide-react';
import { Link } from 'react-router-dom';
import { getProfileGuidance, type ProfileGuidance } from '../../services/profileGuidance';

const profileNames: Record<string, string> = {
  ER: 'Violoncelo', EL: 'Harpa', BR: 'Violino', BL: 'Flauta',
  P01: 'Uso intensivo e focado', P02: 'Uso diversificado',
};

function comparisonText(guide: ProfileGuidance) {
  if (guide.comparison_status === 'PERFIL_ALTERADO') {
    const anterior = guide.previous_profile_id!;
    return `Na janela anterior: ${profileNames[anterior] ?? anterior} (${anterior}). Agora: ${profileNames[guide.profile_id!] ?? guide.profile_id} (${guide.profile_id}).`;
  }
  if (guide.comparison_status === 'MANTEVE_PERFIL') {
    const perfil = guide.profile_id!;
    return `Seu perfil permaneceu ${profileNames[perfil] ?? perfil} (${perfil}) em relação à janela publicada anterior.`;
  }
  return 'Ainda não há perfil anterior publicado para comparar.';
}

const baseText = {
  MODELO_ML: 'Regra do catálogo · baseada no perfil do modelo',
  SEM_PERFIL: 'Orientação geral do catálogo',
} as const;

export function ProfileLearningGuide({ companyId, month }: { companyId: string; month: string }) {
  const [guide, setGuide] = useState<ProfileGuidance>();
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setGuide(undefined); setFailed(false);
    getProfileGuidance(companyId, month, controller.signal)
      .then((response) => { if (!controller.signal.aborted) setGuide(response); })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    return () => controller.abort();
  }, [attempt, companyId, month]);

  return <section className="rounded-2xl border border-white/10 bg-[#113e3e] p-5 sm:p-6" aria-labelledby="profile-guide-title">
    <p className="text-xs font-semibold uppercase tracking-[.14em] text-[#9af3df]">Um próximo passo, no seu ritmo</p>
    <h2 id="profile-guide-title" className="mt-2 font-poppins text-lg font-semibold">Aprenda com o Maestro</h2>
    {!guide && !failed && <p role="status" className="mt-2 text-sm text-[#b1cbc8]">Buscando lições que combinam com esta janela…</p>}
    {failed && <div className="mt-2 flex flex-wrap items-center gap-3 text-sm text-[#b1cbc8]">
      <p>Não foi possível carregar as sugestões desta janela.</p>
      <button type="button" className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-white/20 px-3 hover:bg-white/10"
        onClick={() => setAttempt(value => value + 1)}> <RefreshCw size={15} aria-hidden="true" /> Tentar novamente</button>
    </div>}
    {guide && <>
      {guide.profile_status === 'PUBLICADO' ? <p className="mt-2 text-sm text-[#b1cbc8]">
        Perfil {guide.profile_id} · {guide.profile_name}. {comparisonText(guide)}
      </p> : <p className="mt-2 text-sm text-[#b1cbc8]">Ainda não há perfil publicado nesta janela. Mostramos uma lição geral do catálogo.</p>}
      {guide.suggestions.length ? <ul className="mt-4 grid gap-3 sm:grid-cols-2">
        {guide.suggestions.map((suggestion) => <li key={`${suggestion.source}:${suggestion.lesson_code}`} className="rounded-xl border border-white/10 bg-white/[.04] p-4">
          <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9af3df]">{baseText[suggestion.base]}</p>
          <h3 className="mt-1 font-semibold text-white">{suggestion.title}</h3>
          <p className="mt-2 text-sm leading-5 text-[#c6d9d6]">{suggestion.rationale}</p>
          <details className="mt-2 text-xs text-[#9cb9b5]">
            <summary className="cursor-pointer font-medium">Como essa lição foi escolhida</summary>
            <p className="mt-1">{suggestion.source === 'REGRA_CATALOGO' ? `Regra ${suggestion.rule}.` : `Fallback ${suggestion.rule}.`}
              {suggestion.base === 'MODELO_ML' && guide.model_version ? ` O perfil veio do modelo ${guide.model_version}.` : ''}
              {suggestion.evidence ? ` Evidência: ${suggestion.evidence}.` : ''}</p>
          </details>
          <Link className="mt-3 inline-flex min-h-10 items-center gap-2 rounded-lg bg-[#9af3df] px-3 text-sm font-semibold text-[#003b37] hover:bg-white focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white"
            to={`/colaborador/aprendizado?licao=${encodeURIComponent(suggestion.lesson_code)}`}>
            Abrir lição <BookOpen size={15} aria-hidden="true" /><ArrowRight size={15} aria-hidden="true" />
          </Link>
        </li>)}
      </ul> : <p className="mt-3 text-sm text-[#b1cbc8]">Nenhuma lição do catálogo está publicada para esta orientação.</p>}
      <p className="mt-4 border-t border-white/10 pt-3 text-xs leading-5 text-[#9cb9b5]">
        O perfil descreve hábitos observados, não competência ou produtividade. As lições são práticas opcionais; não prometem alterar o indicador.
      </p>
    </>}
  </section>;
}
