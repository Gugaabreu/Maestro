import {
  Building2, CalendarDays, Camera, CheckCircle2, CircleAlert, IdCard, KeyRound,
  LoaderCircle, LockKeyhole, Mail, Pencil, ShieldCheck, Trash2, UserRound, UsersRound, X,
  type LucideIcon,
} from 'lucide-react';
import { type ChangeEvent, type FormEvent, type ReactNode, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AppShell } from '../components/layout/AppShell';
import { RankingWeightsSettings } from '../components/analytics/RankingWeightsSettings';
import { useModalFocus } from '../hooks/useModalFocus';
import { ApiError } from '../services/api';
import { changeMyPassword, getMyProfile, profileDisplayName, updateMyPresentation, type MyProfile } from '../services/profile';
import { clearLocalSession } from '../services/session';
import { useAuthStore } from '../store/authStore';
import { getInitials, roleLabel } from '../types/auth';

function message(error: unknown, fallback: string) {
  return error instanceof ApiError || error instanceof Error ? error.message : fallback;
}

function formatDate(value: string | null, withTime = false) {
  if (!value) return 'Não informado';
  return new Intl.DateTimeFormat('pt-BR', withTime
    ? { dateStyle: 'medium', timeStyle: 'short' }
    : { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(withTime ? value : `${value}T12:00:00Z`));
}

export function Profile() {
  const user = useAuthStore((state) => state.user);
  const updateUser = useAuthStore((state) => state.updateUser);
  const navigate = useNavigate();
  const [profile, setProfile] = useState<MyProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState(false);
  const [preferredName, setPreferredName] = useState('');
  const [avatar, setAvatar] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [passwordOpen, setPasswordOpen] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    void getMyProfile(controller.signal).then((data) => {
      setProfile(data);
      setPreferredName(data.nomePreferencia ?? '');
      setAvatar(data.avatarDataUrl);
      updateUser({
        name: profileDisplayName(data),
        avatarDataUrl: data.avatarDataUrl,
        company: data.empresaId ? { id: data.empresaId, name: data.empresaNome ?? data.empresaId } : null,
      });
    }).catch((caught) => {
      if (!(caught instanceof DOMException && caught.name === 'AbortError')) {
        setError(message(caught, 'Não foi possível carregar seu perfil.'));
      }
    }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [updateUser]);

  if (!user) return null;

  async function savePresentation() {
    setSaving(true); setError(null); setSuccess(null);
    try {
      const updated = await updateMyPresentation(preferredName, avatar);
      setProfile(updated);
      setPreferredName(updated.nomePreferencia ?? '');
      setAvatar(updated.avatarDataUrl);
      updateUser({
        name: profileDisplayName(updated),
        avatarDataUrl: updated.avatarDataUrl,
        company: updated.empresaId
          ? { id: updated.empresaId, name: updated.empresaNome ?? updated.empresaId }
          : null,
      });
      setEditing(false);
      setSuccess('Perfil atualizado com sucesso.');
    } catch (caught) {
      setError(message(caught, 'Não foi possível atualizar seu perfil.'));
    } finally {
      setSaving(false);
    }
  }

  function cancelEdit() {
    setPreferredName(profile?.nomePreferencia ?? '');
    setAvatar(profile?.avatarDataUrl ?? null);
    setEditing(false); setError(null);
  }

  function readAvatar(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
      setError('Use uma imagem PNG, JPEG ou WebP.'); return;
    }
    if (file.size > 1024 * 1024) {
      setError('A imagem deve possuir no máximo 1 MB.'); return;
    }
    const reader = new FileReader();
    reader.onload = () => { setAvatar(String(reader.result)); setError(null); };
    reader.onerror = () => setError('Não foi possível ler a imagem selecionada.');
    reader.readAsDataURL(file);
  }

  function passwordChanged() {
    clearLocalSession();
    navigate('/login', { replace: true });
  }

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-6xl pb-8">
        <header><p className="text-sm font-semibold text-maestro-teal">Conta</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Meu perfil</h1><p className="mt-2 text-sm text-slate-500">Consulte seus dados profissionais e gerencie sua apresentação e segurança.</p></header>
        {error && <div role="alert" className="mt-6 flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 p-3.5 text-sm text-red-700"><CircleAlert size={18} />{error}</div>}
        {success && <div role="status" className="mt-6 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3.5 text-sm text-emerald-700"><CheckCircle2 size={18} />{success}</div>}

        {loading ? <ProfileSkeleton /> : profile && <>
          <article className="mt-7 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-7">
            <div className="flex flex-col gap-6 sm:flex-row sm:items-center">
              <div className="relative h-24 w-24 shrink-0">
                <span className="flex h-full w-full items-center justify-center overflow-hidden rounded-full bg-maestro-navy text-2xl font-semibold text-white ring-4 ring-maestro-teal/10">{avatar ? <img src={avatar} alt={`Foto de ${profileDisplayName(profile)}`} className="h-full w-full object-cover" /> : getInitials(profileDisplayName(profile))}</span>
                {editing && <label className="absolute -bottom-1 -right-1 flex h-9 w-9 cursor-pointer items-center justify-center rounded-full bg-maestro-orange text-white shadow-md hover:bg-[#df3500]" title="Escolher foto"><Camera size={17} /><input type="file" accept="image/png,image/jpeg,image/webp" onChange={readAvatar} className="sr-only" /></label>}
              </div>
              <div className="min-w-0 flex-1">
                {editing ? <label className="block max-w-md"><span className="mb-1.5 block text-xs font-semibold text-slate-500">Nome de preferência</span><input maxLength={100} value={preferredName} onChange={(event) => setPreferredName(event.target.value)} placeholder={profile.nomeCompleto} className="h-11 w-full rounded-lg border border-slate-300 px-3 text-sm outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15" /></label> : <><h2 className="truncate font-poppins text-2xl font-semibold text-maestro-navy">{profileDisplayName(profile)}</h2><p className="mt-1 text-sm text-slate-500">{profile.cargo ?? roleLabel[user.role]}</p><div className="mt-3 flex flex-wrap items-center gap-2 text-xs"><span className="rounded-full bg-maestro-teal/10 px-2.5 py-1 font-semibold text-maestro-teal">{profile.departamentoNome ?? 'Sem departamento'}</span><span className={`rounded-full px-2.5 py-1 font-semibold ${profile.ativo ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}>{profile.ativo ? 'Conta ativa' : 'Conta inativa'}</span></div></>}
              </div>
              <div className="flex flex-wrap gap-2 sm:self-start">
                {editing ? <><button type="button" onClick={cancelEdit} disabled={saving} className="h-10 rounded-lg border border-slate-300 px-4 text-sm font-semibold text-slate-600">Cancelar</button><button type="button" onClick={() => void savePresentation()} disabled={saving} className="inline-flex h-10 items-center gap-2 rounded-lg bg-maestro-orange px-4 text-sm font-semibold text-white disabled:opacity-60">{saving && <LoaderCircle className="animate-spin" size={16} />}Salvar</button>{avatar && <button type="button" onClick={() => setAvatar(null)} className="inline-flex h-10 items-center gap-2 rounded-lg px-3 text-sm font-semibold text-red-600 hover:bg-red-50"><Trash2 size={16} />Remover foto</button>}</> : <button type="button" onClick={() => { setEditing(true); setSuccess(null); }} className="inline-flex h-10 items-center gap-2 rounded-lg border border-slate-300 px-4 text-sm font-semibold text-slate-600 hover:border-maestro-teal hover:text-maestro-teal"><Pencil size={16} />Editar perfil</button>}
              </div>
            </div>
          </article>

          <div className="mt-5 grid gap-5 lg:grid-cols-2">
            {profile.perfil === 'TENANT_ADMIN' && <div className="lg:col-span-2"><RankingWeightsSettings /></div>}
            <ProfileSection icon={UserRound} title="Informações pessoais"><ProfileField icon={UserRound} label="Nome completo" value={profile.nomeCompleto} /><ProfileField icon={Mail} label="E-mail corporativo" value={profile.email} /><ProfileField icon={IdCard} label="Identificador" value={profile.id} /></ProfileSection>
            <ProfileSection icon={Building2} title="Informações profissionais"><ProfileField icon={Building2} label="Empresa" value={profile.empresaNome} /><ProfileField icon={UsersRound} label="Departamento" value={profile.departamentoNome} /><ProfileField icon={IdCard} label="Cargo" value={profile.cargo} /><ProfileField icon={UserRound} label="Senioridade" value={profile.senioridade} /><ProfileField icon={UsersRound} label="Gerente responsável" value={profile.gerenteNome} /><ProfileField icon={CalendarDays} label="Data de contratação" value={formatDate(profile.dataContratacao)} /><ProfileField icon={Building2} label="Centro de custo" value={profile.centroCusto} /><p className="pt-1 text-[11px] leading-5 text-slate-400">Para corrigir estas informações, entre em contato com o administrador.</p></ProfileSection>
            <ProfileSection icon={LockKeyhole} title="Segurança da conta"><ProfileField icon={ShieldCheck} label="Perfil de acesso" value={roleLabel[user.role]} /><ProfileField icon={CalendarDays} label="Último acesso" value={formatDate(profile.ultimoAcesso, true)} /><button type="button" onClick={() => { setPasswordOpen(true); setSuccess(null); }} className="mt-2 inline-flex h-10 items-center gap-2 rounded-lg border border-slate-300 px-4 text-sm font-semibold text-slate-600 hover:border-maestro-teal hover:text-maestro-teal"><KeyRound size={16} />Alterar senha</button></ProfileSection>
            <ProfileSection icon={ShieldCheck} title="Privacidade e acesso"><p className="text-sm leading-6 text-slate-600">Seus indicadores pessoais apoiam seu desenvolvimento e o uso responsável de IA. O conteúdo de prompts e respostas não é armazenado pela plataforma.</p><div className="mt-4 rounded-xl bg-slate-50 p-4 text-xs leading-5 text-slate-500">Seu perfil permite consultar apenas os seus próprios dados e informações disponíveis para colaboradores.</div></ProfileSection>
          </div>
        </>}
      </section>
      {passwordOpen && <PasswordDialog onClose={() => setPasswordOpen(false)} onChanged={passwordChanged} />}
    </AppShell>
  );
}

function ProfileSection({ icon: Icon, title, children }: { icon: LucideIcon; title: string; children: ReactNode }) {
  return <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6"><div className="mb-5 flex items-center gap-3"><span className="flex h-9 w-9 items-center justify-center rounded-lg bg-maestro-teal/10 text-maestro-teal"><Icon size={18} /></span><h2 className="font-poppins text-base font-semibold text-maestro-navy">{title}</h2></div><div className="space-y-4">{children}</div></section>;
}

function ProfileField({ icon: Icon, label, value }: { icon: LucideIcon; label: string; value: string | null | undefined }) {
  return <div className="flex items-start gap-3"><Icon className="mt-0.5 shrink-0 text-slate-400" size={16} /><div className="min-w-0"><p className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">{label}</p><p className="mt-0.5 break-words text-sm font-medium text-slate-700">{value || 'Não informado'}</p></div></div>;
}

function PasswordDialog({ onClose, onChanged }: { onClose: () => void; onChanged: () => void }) {
  const dialogRef = useModalFocus<HTMLDivElement>(onClose);
  const [current, setCurrent] = useState(''); const [next, setNext] = useState(''); const [confirmation, setConfirmation] = useState('');
  const [saving, setSaving] = useState(false); const [error, setError] = useState<string | null>(null);
  async function submit(event: FormEvent) {
    event.preventDefault();
    if (next !== confirmation) { setError('A confirmação não corresponde à nova senha.'); return; }
    setSaving(true); setError(null);
    try { await changeMyPassword(current, next); onChanged(); }
    catch (caught) { setError(message(caught, 'Não foi possível alterar sua senha.')); setSaving(false); }
  }
  return <div className="fixed inset-0 z-[70] flex items-center justify-center bg-maestro-navy/45 p-4"><button type="button" aria-label="Fechar" onClick={onClose} className="absolute inset-0" /><div ref={dialogRef} role="dialog" aria-modal="true" aria-labelledby="password-title" tabIndex={-1} className="relative w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl"><form onSubmit={submit}><div className="flex items-start justify-between"><div><span className="flex h-10 w-10 items-center justify-center rounded-xl bg-maestro-teal/10 text-maestro-teal"><KeyRound size={19} /></span><h2 id="password-title" className="mt-4 font-poppins text-xl font-semibold text-maestro-navy">Alterar senha</h2><p className="mt-1 text-sm text-slate-500">Após a alteração, entre novamente com a nova senha.</p></div><button type="button" onClick={onClose} aria-label="Fechar" className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"><X size={19} /></button></div>{error && <p role="alert" className="mt-4 rounded-lg bg-red-50 p-3 text-sm text-red-700">{error}</p>}<div className="mt-5 space-y-4"><PasswordField label="Senha atual" value={current} onChange={setCurrent} /><PasswordField label="Nova senha" value={next} onChange={setNext} /><PasswordField label="Confirmar nova senha" value={confirmation} onChange={setConfirmation} /></div><p className="mt-3 text-xs text-slate-400">Use entre 12 e 72 caracteres.</p><div className="mt-6 flex justify-end gap-3"><button type="button" onClick={onClose} disabled={saving} className="h-10 rounded-lg border border-slate-300 px-4 text-sm font-semibold text-slate-600">Cancelar</button><button type="submit" disabled={saving} className="inline-flex h-10 items-center gap-2 rounded-lg bg-maestro-orange px-4 text-sm font-semibold text-white disabled:opacity-60">{saving && <LoaderCircle className="animate-spin" size={16} />}Alterar senha</button></div></form></div></div>;
}

function PasswordField({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return <label className="block"><span className="mb-1.5 block text-sm font-medium text-slate-600">{label}</span><input required minLength={12} maxLength={72} type="password" value={value} onChange={(event) => onChange(event.target.value)} className="h-11 w-full rounded-lg border border-slate-300 px-3 text-sm outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15" /></label>;
}

function ProfileSkeleton() {
  return <div aria-label="Carregando perfil" className="mt-7 animate-pulse space-y-5"><div className="h-44 rounded-2xl bg-slate-200" /><div className="grid gap-5 lg:grid-cols-2"><div className="h-72 rounded-2xl bg-slate-200" /><div className="h-72 rounded-2xl bg-slate-200" /></div></div>;
}
