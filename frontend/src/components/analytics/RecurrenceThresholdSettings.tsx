import { useEffect, useMemo, useState } from 'react';
import { CircleAlert, Gauge, LoaderCircle, Save } from 'lucide-react';
import { ApiError } from '../../services/api';
import {
  getRecurrenceSettings,
  saveRecurrenceSettings,
  simulateRecurrence,
  type RecurrenceSettings,
  type RecurrenceSimulation,
} from '../../services/ranking';
import { useAnalysisFilters } from '../../store/analysisFilters';

const LIMIAR_MINIMO = 1;
const LIMIAR_MAXIMO = 100000;
const REDUCAO_MINIMA = 0.01;
const REDUCAO_MAXIMA = 100;

const inteiro = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });
const dolar = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 4 });

/** Texto exibido para cada estado econômico devolvido pelo backend. O frontend não recalcula a fórmula. */
const explicacaoEconomica: Record<RecurrenceSimulation['estadoEconomico'], string> = {
  DISPONIVEL: 'Os valores abaixo são uma projeção a partir dos tokens já registrados e dos preços do catálogo. Não são faturamento nem economia realizada.',
  SEM_CONTEXTOS_ATIVADOS: 'Nenhum grupo de projeto e aplicativo chega a esse número de pedidos no mês escolhido. Sem grupos ativados não há o que estimar.',
  PREMISSAS_INCOMPLETAS: 'Informe o custo de criação da solução e a redução esperada para o sistema estimar o retorno. O Maestro não preenche valores econômicos por conta própria.',
  PRECOS_OU_TOKENS_INCOMPLETOS: 'Pelo menos um modelo usado nesses grupos não tem preço de entrada ou de saída no catálogo. Sem preço completo o custo fica indisponível, e o sistema não substitui a ausência por zero.',
};

function mensagemDeErro(erro: unknown) {
  if (erro instanceof ApiError) {
    if (erro.status === 401) return 'Não foi possível confirmar sua sessão. Entre novamente e, se persistir, acione o suporte técnico.';
    if (erro.status === 403) return 'Sua conta não tem permissão para ver ou alterar esta configuração. Confirme se está usando o perfil Admin da Empresa.';
    return erro.message;
  }
  return 'Não foi possível concluir a operação.';
}

/** Campo numérico opcional: string vazia representa ausência, não zero. */
function paraNumeroOpcional(valor: string) {
  const texto = valor.trim();
  if (!texto) return null;
  const numero = Number(texto);
  return Number.isFinite(numero) ? numero : Number.NaN;
}

export function RecurrenceThresholdSettings() {
  const mes = useAnalysisFilters((state) => state.referenceMonth);
  const periodo = `${mes}-01`;

  const [limiar, setLimiar] = useState('10');
  const [custo, setCusto] = useState('');
  const [reducao, setReducao] = useState('');
  const [vigente, setVigente] = useState<RecurrenceSettings | null>(null);
  const [carregando, setCarregando] = useState(true);
  const [falhaNaCarga, setFalhaNaCarga] = useState(false);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState('');
  const [sucesso, setSucesso] = useState('');
  const [simulacao, setSimulacao] = useState<RecurrenceSimulation | null>(null);
  const [simulando, setSimulando] = useState(false);
  const [falhaNaSimulacao, setFalhaNaSimulacao] = useState(false);

  const limiarNumero = Number(limiar.trim());
  const custoNumero = paraNumeroOpcional(custo);
  const reducaoNumero = paraNumeroOpcional(reducao);

  const invalido = useMemo(() => {
    if (!Number.isInteger(limiarNumero) || limiarNumero < LIMIAR_MINIMO || limiarNumero > LIMIAR_MAXIMO) {
      return `O limiar deve ser um número inteiro de ${inteiro.format(LIMIAR_MINIMO)} a ${inteiro.format(LIMIAR_MAXIMO)} pedidos.`;
    }
    if (custoNumero !== null && (Number.isNaN(custoNumero) || custoNumero < 0)) {
      return 'O custo de criação da solução não pode ser negativo, ou pode ficar em branco.';
    }
    if (reducaoNumero !== null
      && (Number.isNaN(reducaoNumero) || reducaoNumero < REDUCAO_MINIMA || reducaoNumero > REDUCAO_MAXIMA)) {
      return `A redução esperada deve estar entre ${REDUCAO_MINIMA.toLocaleString('pt-BR', { minimumFractionDigits: 2 })}% e ${REDUCAO_MAXIMA}%, ou ficar em branco.`;
    }
    return '';
  }, [limiarNumero, custoNumero, reducaoNumero]);

  useEffect(() => {
    const controller = new AbortController();
    getRecurrenceSettings(controller.signal).then((resultado) => {
      setVigente(resultado);
      setLimiar(String(resultado.minimoChamadas));
      setCusto(resultado.custoCriacaoSolucaoUsd === null ? '' : String(resultado.custoCriacaoSolucaoUsd));
      setReducao(resultado.reducaoEsperadaPercentual === null ? '' : String(resultado.reducaoEsperadaPercentual));
    }).catch((capturado: unknown) => {
      if (!controller.signal.aborted) {
        setFalhaNaCarga(true);
        setErro(mensagemDeErro(capturado));
      }
    }).finally(() => {
      if (!controller.signal.aborted) setCarregando(false);
    });
    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (carregando || falhaNaCarga || invalido) return;
    const controller = new AbortController();
    const agendado = setTimeout(() => {
      setSimulando(true);
      setFalhaNaSimulacao(false);
      simulateRecurrence(periodo, {
        minimoChamadas: limiarNumero,
        custoCriacaoSolucaoUsd: custoNumero,
        reducaoEsperadaPercentual: reducaoNumero,
      }).then((resultado) => {
        if (!controller.signal.aborted) setSimulacao(resultado);
      }).catch(() => {
        if (!controller.signal.aborted) {
          setFalhaNaSimulacao(true);
          setSimulacao(null);
        }
      }).finally(() => {
        if (!controller.signal.aborted) setSimulando(false);
      });
    }, 400);
    return () => {
      clearTimeout(agendado);
      controller.abort();
    };
  }, [carregando, falhaNaCarga, invalido, periodo, limiarNumero, custoNumero, reducaoNumero]);

  async function salvar() {
    setSalvando(true);
    setErro('');
    setSucesso('');
    try {
      const resultado = await saveRecurrenceSettings({
        minimoChamadas: limiarNumero,
        custoCriacaoSolucaoUsd: custoNumero,
        reducaoEsperadaPercentual: reducaoNumero,
      });
      setVigente(resultado);
      setLimiar(String(resultado.minimoChamadas));
      setCusto(resultado.custoCriacaoSolucaoUsd === null ? '' : String(resultado.custoCriacaoSolucaoUsd));
      setReducao(resultado.reducaoEsperadaPercentual === null ? '' : String(resultado.reducaoEsperadaPercentual));
      setSucesso(`Configuração salva. A tela Recomendações do agente passa a usar ${inteiro.format(resultado.minimoChamadas)} pedidos como limiar.`);
    } catch (capturado) {
      setErro(`Não foi possível salvar a configuração: ${mensagemDeErro(capturado)}`);
    } finally {
      setSalvando(false);
    }
  }

  const alterado = vigente !== null && limiarNumero !== vigente.minimoChamadas;

  return (
    <section aria-labelledby="recurrence-threshold-title" className="rounded-2xl bg-white p-5 sm:p-7">
      <div className="mb-5 flex items-center gap-3">
        <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-maestro-teal/10 text-maestro-teal"><Gauge size={18} aria-hidden="true" /></span>
        <div>
          <h2 id="recurrence-threshold-title" className="font-poppins text-base font-semibold text-maestro-navy">Quando o agente deve sugerir uma solução?</h2>
          <p className="mt-1 text-xs text-slate-500">Defina quantos pedidos repetidos ativam uma recomendação e veja o efeito antes de salvar.</p>
        </div>
      </div>

      {erro && <p role="alert" className="mb-4 flex items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800"><CircleAlert size={17} />{erro}</p>}
      {sucesso && <p role="status" className="mb-4 rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">{sucesso}</p>}

      {carregando ? <div role="status" className="flex items-center gap-2 py-4 text-sm text-slate-500"><LoaderCircle size={17} className="animate-spin" />Carregando configuração…</div> : <>
        <div className="mb-6 rounded-xl bg-maestro-navy p-5 text-sm leading-6 text-emerald-50">
          <p><strong className="font-semibold text-white">Uso repetitivo</strong> é o mesmo projeto e o mesmo aplicativo aparecerem várias vezes no mês, em pedidos concluídos dentro das regras de uso da empresa. O Maestro conta pedidos de IA, não pessoas nem produtividade. Quando a contagem de um grupo chega ao limiar abaixo, o agente sugere conversar com a equipe sobre uma solução reutilizável.</p>
          <p className="mt-3">O limiar vigente é de <strong className="font-semibold text-white">{inteiro.format(vigente?.minimoChamadas ?? 10)} pedidos</strong>, <span>{vigente?.configurado ? 'definido pela sua empresa' : 'no padrão do sistema'}</span>.</p>
        </div>

        <div className="grid gap-4 md:grid-cols-3">
          <label className="rounded-xl bg-[#f2f2f1] p-5 text-sm font-semibold text-maestro-navy">Pedidos para ativar
            <span className="mt-2 block text-xs font-normal text-slate-500">De 1 a 100.000. Obrigatório.</span>
            <input type="number" inputMode="numeric" min={LIMIAR_MINIMO} max={LIMIAR_MAXIMO} step={1} value={limiar}
              onChange={(evento) => setLimiar(evento.target.value)} disabled={salvando || falhaNaCarga}
              className="mt-5 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          </label>
          <label className="rounded-xl bg-[#f2f2f1] p-5 text-sm font-semibold text-maestro-navy">Custo de criar a solução (US$)
            <span className="mt-2 block text-xs font-normal text-slate-500">Premissa da sua equipe. Pode ser zero ou ficar em branco.</span>
            <input type="number" inputMode="decimal" min={0} step="0.01" value={custo}
              onChange={(evento) => setCusto(evento.target.value)} disabled={salvando || falhaNaCarga}
              className="mt-5 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          </label>
          <label className="rounded-xl bg-[#f2f2f1] p-5 text-sm font-semibold text-maestro-navy">Redução esperada por pedido (%)
            <span className="mt-2 block text-xs font-normal text-slate-500">De 0,01% a 100%. Pode ficar em branco.</span>
            <input type="number" inputMode="decimal" min={REDUCAO_MINIMA} max={REDUCAO_MAXIMA} step="0.01" value={reducao}
              onChange={(evento) => setReducao(evento.target.value)} disabled={salvando || falhaNaCarga}
              className="mt-5 min-h-11 w-full rounded-lg border border-slate-200 bg-white px-3 font-normal" />
          </label>
        </div>

        {invalido && <p role="alert" className="mt-4 flex items-center gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900"><CircleAlert size={17} />{invalido}</p>}

        {falhaNaCarga && <p className="mt-4 text-sm text-slate-600">Os controles foram desativados para não salvar o padrão sem confirmar a configuração atual. Atualize a página após corrigir a autenticação ou a permissão.</p>}

        <section aria-labelledby="recurrence-simulation-title" className="mt-6 rounded-xl border border-slate-200 p-5">
          <h3 id="recurrence-simulation-title" className="font-poppins text-sm font-semibold text-maestro-navy">Efeito deste limiar em {mes}</h3>
          {simulando && <p role="status" className="mt-3 flex items-center gap-2 text-sm text-slate-500"><LoaderCircle size={16} className="animate-spin" />Simulando…</p>}
          {!simulando && invalido && <p className="mt-3 text-sm text-slate-600">Corrija os valores acima para ver a simulação.</p>}
          {!simulando && !invalido && falhaNaSimulacao && <p role="alert" className="mt-3 text-sm text-rose-800">Não conseguimos simular este limiar agora. Ajuste um valor para tentar de novo.</p>}
          {!simulando && !invalido && !falhaNaSimulacao && simulacao && <>
            <dl className="mt-3 grid gap-4 sm:grid-cols-2">
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Grupos que seriam ativados</dt><dd className="mt-2 font-poppins text-xl text-maestro-navy">{inteiro.format(simulacao.contextosAtivados)}</dd></div>
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Pedidos envolvidos</dt><dd className="mt-2 font-poppins text-xl text-maestro-navy">{inteiro.format(simulacao.chamadasNosContextos)}</dd></div>
            </dl>
            <p className="mt-4 text-sm leading-6 text-slate-700">{explicacaoEconomica[simulacao.estadoEconomico]}</p>
            {simulacao.estadoEconomico === 'DISPONIVEL' && <dl className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Custo atual estimado</dt><dd className="mt-2 font-poppins text-lg text-maestro-navy">US$ {dolar.format(simulacao.custoAtualEstimadoUsd ?? 0)}</dd></div>
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Redução potencial</dt><dd className="mt-2 font-poppins text-lg text-maestro-navy">US$ {dolar.format(simulacao.reducaoPotencialUsd ?? 0)}</dd></div>
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Custo de criação</dt><dd className="mt-2 font-poppins text-lg text-maestro-navy">US$ {dolar.format(simulacao.custoCriacaoTotalUsd ?? 0)}</dd></div>
              <div className="rounded-xl bg-[#f2f2f1] p-4"><dt className="text-xs text-slate-600">Saldo estimado</dt><dd className="mt-2 font-poppins text-lg text-maestro-navy">US$ {dolar.format(simulacao.saldoEstimadoUsd ?? 0)}</dd></div>
            </dl>}
          </>}
        </section>

        <div className="mt-5 flex flex-wrap items-center justify-end gap-3">
          {alterado && <p className="text-xs text-slate-500">Salvar troca o limiar de {inteiro.format(vigente?.minimoChamadas ?? 10)} para {inteiro.format(limiarNumero)} pedidos.</p>}
          <button type="button" onClick={() => void salvar()} disabled={salvando || falhaNaCarga || Boolean(invalido)}
            className="inline-flex min-h-11 items-center gap-2 rounded-lg bg-maestro-navy px-5 text-sm font-semibold text-white disabled:opacity-50">
            {salvando ? <LoaderCircle size={16} className="animate-spin" /> : <Save size={16} />}Salvar configuração
          </button>
        </div>
      </>}
    </section>
  );
}
