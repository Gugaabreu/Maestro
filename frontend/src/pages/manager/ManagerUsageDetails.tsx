import { useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { getManagerUsageDetails, type ManagerUsageDetails } from '../../services/managerUsageDetails';
import { useAuthStore } from '../../store/authStore';
import { ManagerMonthlyCalls, ManagerTokensTrend, ManagerToolTreemap, ManagerUsageCalendar, PolicyTokensColumns, type ManagerUsageDay } from './ManagerUsageCharts';

function shift(month:string,amount:number){const p=month.split('-').map(Number);return new Date(Date.UTC(p[0],p[1]-1+amount,1)).toISOString().slice(0,7);}

export function ManagerUsageDetails(){
  const user=useAuthStore(s=>s.user),previous=new Date();previous.setDate(1);previous.setMonth(previous.getMonth()-1);
  const latest=previous.getFullYear()+'-'+String(previous.getMonth()+1).padStart(2,'0');
  const [end,setEnd]=useState(latest),[count,setCount]=useState(3),[data,setData]=useState<ManagerUsageDetails|null>(null),[loading,setLoading]=useState(true),[failed,setFailed]=useState(false);
  const company=user?.company?.id,start=shift(end,1-count);
  useEffect(()=>{if(!company)return;const c=new AbortController();setLoading(true);setFailed(false);setData(null);getManagerUsageDetails(company,start,end,c.signal).then(v=>{if(!c.signal.aborted)setData(v);}).catch(()=>{if(!c.signal.aborted)setFailed(true);}).finally(()=>{if(!c.signal.aborted)setLoading(false);});return()=>c.abort();},[company,start,end]);
  const days=useMemo<ManagerUsageDay[]>(()=>{if(!data)return[];const grouped=new Map<string,ManagerUsageDetails['porHora']>();data.porHora.forEach(h=>grouped.set(h.dia,[...(grouped.get(h.dia)||[]),h]));const result:ManagerUsageDay[]=[];for(let d=new Date(start+'-01T12:00:00Z');d<new Date(shift(end,1)+'-01T12:00:00Z');d.setUTCDate(d.getUTCDate()+1)){const date=d.toISOString().slice(0,10),hours=grouped.get(date)||[];result.push({date,hours,total:hours.some(h=>h.tokens===null)?null:hours.reduce((s,h)=>s+(h.tokens||0),0)});}return result;},[data,start,end]);
  const calls=useMemo(()=>{const grouped=new Map((data?.chamadasMensais??[]).map(item=>[item.mes,item.chamadas]));const result:Array<{mes:string;chamadas:number}>=[];for(let month=start;month<=end;month=shift(month,1))result.push({mes:month,chamadas:grouped.get(month)??0});return result;},[data,start,end]);
  if(!user)return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1200px] pb-12"><header><p className="text-sm font-semibold text-maestro-teal">Visão do seu departamento</p><h1 className="mt-1 font-poppins text-3xl font-semibold text-maestro-navy sm:text-4xl">Dashboard do departamento</h1><p className="mt-2 text-sm text-slate-600">Tendências e distribuição do uso de IA na equipe.</p></header>
    <div className="mt-5 flex flex-wrap gap-3 rounded-2xl bg-white p-4"><label className="text-xs text-slate-600">Mês final<input type="month" max={latest} value={end} onChange={e=>e.target.value&&setEnd(e.target.value)} className="mt-1 block min-h-10 rounded-lg border px-3 text-sm"/></label><label className="text-xs text-slate-600">Período<select value={count} onChange={e=>setCount(Number(e.target.value))} className="mt-1 block min-h-10 rounded-lg border px-3 text-sm"><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label></div>
    {loading?<p role="status" className="mt-6 rounded-xl bg-white p-6">Carregando dashboard…</p>:failed||!data?<p role="alert" className="mt-6 rounded-xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar o dashboard do departamento.</p>:<><ManagerTokensTrend days={days}/><ManagerUsageCalendar days={days}/><ManagerToolTreemap usage={data.modelos}/><ManagerMonthlyCalls months={calls}/><PolicyTokensColumns months={data.foraPolitica}/></>}
  </main></AppShell>;
}
