import { useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { getManagerUsageDetails, type ManagerUsageDetails } from '../../services/managerUsageDetails';
import { useAuthStore } from '../../store/authStore';
import { ManagerToolTreemap, ManagerUsageCalendar, PolicyTokensColumns } from './ManagerUsageCharts';

function shift(month:string,amount:number){const p=month.split('-').map(Number);return new Date(Date.UTC(p[0],p[1]-1+amount,1)).toISOString().slice(0,7);}
const exact=new Intl.NumberFormat('pt-BR'),compact=new Intl.NumberFormat('pt-BR',{notation:'compact',maximumFractionDigits:1});
type Day={date:string;total:number|null;hours:ManagerUsageDetails['porHora']};
function TokensTrend({days}:{days:Day[]}){
  const weeks:Array<{start:string;end:string;value:number|null}>=[];
  for(let i=0;i<days.length;i+=7){const part=days.slice(i,i+7);weeks.push({start:part[0].date,end:part[part.length-1].date,value:part.some(d=>d.total===null)?null:part.reduce((s,d)=>s+(d.total||0),0)});}
  const avg=weeks.map((_,i)=>{const w=weeks.slice(Math.max(0,i-2),i+1);return w.some(x=>x.value===null)?null:w.reduce((s,x)=>s+(x.value||0),0)/w.length;});
  const ceiling=Math.ceil(Math.max(1,...weeks.map(w=>w.value||0),...avg.map(v=>v||0))*1.12),left=75,right=950,top=26,bottom=238;
  const x=(i:number)=>left+(i+.5)*(right-left)/weeks.length,y=(v:number)=>bottom-v/ceiling*(bottom-top);
  const paths:string[]=[];let segment='';avg.forEach((v,i)=>{if(v===null){if(segment)paths.push(segment);segment='';}else segment=segment?segment+' L '+x(i)+' '+y(v):'M '+x(i)+' '+y(v);});if(segment)paths.push(segment);
  return <section className="mt-8"><h2 className="font-poppins text-2xl font-semibold text-maestro-navy">01. Tokens ao longo do tempo</h2><div className="mt-4 rounded-2xl bg-white p-5 sm:p-6"><div className="flex flex-wrap justify-between gap-3 text-sm text-slate-600"><span>Total de tokens por semana</span><span className="flex gap-4 text-xs"><span><i className="mr-2 inline-block h-2.5 w-2.5 rounded-sm bg-maestro-yellow"/>Tokens</span><span><i className="mr-2 inline-block w-5 border-t-2 border-maestro-teal align-middle"/>Média das últimas 3 semanas</span></span></div><div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[660px] w-full" viewBox="0 0 1000 285" role="img" aria-label={weeks.map(w=>w.start+' a '+w.end+': '+(w.value===null?'tokens incompletos':exact.format(w.value)+' tokens')).join('; ')}>{[0,.5,1].map(r=><g key={r}><line x1={left} x2={right} y1={y(ceiling*r)} y2={y(ceiling*r)} stroke={r===0?'#94a3b8':'#e2e8f0'} strokeDasharray={r===0?undefined:'4 5'}/><text x={left-10} y={y(ceiling*r)+4} textAnchor="end" fill="#64748b" fontSize="12">{compact.format(Math.round(ceiling*r))}</text></g>)}{weeks.map((w,i)=><g key={w.start}>{w.value===null?<text x={x(i)} y={bottom-8} textAnchor="middle" fill="#b45309">—</text>:<rect x={x(i)-Math.min(17,350/weeks.length)} y={y(w.value)} width={Math.min(34,700/weeks.length)} height={bottom-y(w.value)} rx="3" fill="#ffbc11"><title>{w.start+' a '+w.end+': '+exact.format(w.value)+' tokens'}</title></rect>}{(weeks.length<=13||i%2===0)&&<text x={x(i)} y="263" textAnchor="middle" fill="#64748b" fontSize="11">{w.start.slice(8,10)+'/'+w.start.slice(5,7)}</text>}</g>)}{paths.map((p,i)=><path key={i} d={p} fill="none" stroke="#0a837f" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>)}</svg></div><p className="mt-2 text-xs text-slate-500">A linha mostra a média móvel de até três semanas, incluindo a semana atual.</p></div></section>;
}

export function ManagerUsageDetails(){
  const user=useAuthStore(s=>s.user),previous=new Date();previous.setDate(1);previous.setMonth(previous.getMonth()-1);
  const latest=previous.getFullYear()+'-'+String(previous.getMonth()+1).padStart(2,'0');
  const [end,setEnd]=useState(latest),[count,setCount]=useState(3),[data,setData]=useState<ManagerUsageDetails|null>(null),[loading,setLoading]=useState(true),[failed,setFailed]=useState(false);
  const company=user?.company?.id,start=shift(end,1-count);
  useEffect(()=>{if(!company)return;const c=new AbortController();setLoading(true);setFailed(false);setData(null);getManagerUsageDetails(company,start,end,c.signal).then(v=>{if(!c.signal.aborted)setData(v);}).catch(()=>{if(!c.signal.aborted)setFailed(true);}).finally(()=>{if(!c.signal.aborted)setLoading(false);});return()=>c.abort();},[company,start,end]);
  const days=useMemo<Day[]>(()=>{if(!data)return[];const grouped=new Map<string,ManagerUsageDetails['porHora']>();data.porHora.forEach(h=>grouped.set(h.dia,[...(grouped.get(h.dia)||[]),h]));const result:Day[]=[];for(let d=new Date(start+'-01T12:00:00Z');d<new Date(shift(end,1)+'-01T12:00:00Z');d.setUTCDate(d.getUTCDate()+1)){const date=d.toISOString().slice(0,10),hours=grouped.get(date)||[];result.push({date,hours,total:hours.some(h=>h.tokens===null)?null:hours.reduce((s,h)=>s+(h.tokens||0),0)});}return result;},[data,start,end]);
  if(!user)return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1200px] pb-12"><header><p className="text-sm font-semibold text-maestro-teal">Visão do seu departamento</p><h1 className="mt-1 font-poppins text-3xl font-semibold text-maestro-navy sm:text-4xl">Detalhes de uso</h1><p className="mt-2 text-sm text-slate-600">Tendências e distribuição do uso de IA na equipe.</p></header>
    <div className="mt-5 flex flex-wrap gap-3 rounded-2xl bg-white p-4"><label className="text-xs text-slate-600">Mês final<input type="month" max={latest} value={end} onChange={e=>e.target.value&&setEnd(e.target.value)} className="mt-1 block min-h-10 rounded-lg border px-3 text-sm"/></label><label className="text-xs text-slate-600">Período<select value={count} onChange={e=>setCount(Number(e.target.value))} className="mt-1 block min-h-10 rounded-lg border px-3 text-sm"><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label></div>
    {loading?<p role="status" className="mt-6 rounded-xl bg-white p-6">Carregando detalhes…</p>:failed||!data?<p role="alert" className="mt-6 rounded-xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar os detalhes de uso.</p>:<><TokensTrend days={days}/><ManagerToolTreemap usage={data.modelos}/><ManagerUsageCalendar days={days}/><PolicyTokensColumns months={data.foraPolitica}/></>}
  </main></AppShell>;
}
