import fs from 'node:fs/promises';
import { FileBlob, PresentationFile } from 'file:///C:/Users/be_volpi/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/@oai/artifact-tool/dist/artifact_tool.mjs';

const sourcePath = 'C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/artefatos/MAESTRO_Business_Model_Canvas.pptx';
const buildDir = 'C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/.codex-bmc-build';
const presentation = await PresentationFile.importPptx(await FileBlob.load(sourcePath));
const font = 'Arial';
const navy = '#17435C';
const dark = '#142B3B';
const teal = '#147D83';
const coral = '#E36E47';
const amber = '#A66B12';
const muted = '#526779';
const pale = '#F4F7FA';
const line = '#DCE4E9';

const setText = (id, text, style = {}) => {
  const shape = presentation.resolve(id);
  shape.text = text;
  if (Object.keys(style).length) shape.text.style = { typeface: font, ...style };
};

// Slide 1: update the original editable BMC in place.
setText('sh/k3yl0zql', 'OLAP empresarial para entender uso, eficiência, custo e governança de IA por pessoa, área e empresa', {fontSize:15.5,color:muted});
setText('sh/65g3298r', 'MVP 1  •  DADOS + PERFIL', {fontSize:12,bold:true,color:teal,alignment:'center'});
setText('sh/wn6dc7eh', '• QSOFT: produto, domínio e implantação B2B\n• Empresas clientes: dados, estrutura e políticas\n• Provedores de IA e ferramentas corporativas\n• Nuvem, banco de dados e integrações', {fontSize:14,color:dark});
setText('sh/5sfepcfe', '• Ingerir e validar os dados\n• Calcular e reconciliar MET-01 a MET-10\n• Entregar visões OLAP seguras por perfil', {fontSize:13.5,color:dark});
setText('sh/1cvuxc7e', '• Fato de uso e dimensões de empresa, pessoa, departamento, ferramenta e período\n• Contrato de métricas e base sintética para validar os cálculos\n• Frontend, API, BFF e PostgreSQL\n• Regras de acesso, privacidade e auditoria', {fontSize:13.1,color:dark});
setText('sh/ozmd8r65', '• Converte registros dispersos em evidências de uso, eficiência, custo e governança\n• Explica cada métrica com período, unidade, cobertura e estado do dado\n• Cria um perfil individual progressivo, no estilo Spotify, conforme novos dados são processados\n• Combina visão da empresa, departamento e colaborador, incluindo ranking de equipe', {fontSize:14.3,color:dark});
setText('sh/uxgjq907', '• Admin configura cadastros e pesos das métricas\n• Gestor acompanha o departamento e o ranking\n• Colaborador consulta seus dados e perfil progressivo\n• MVP 1 é descritivo: sem recomendações ou ações', {fontSize:13.3,color:dark});
setText('sh/j2pkne14', '• Plataforma web com acesso por perfil\n• Importação e processamento de dados\n• API e BFF para as visões\n• Venda consultiva B2B pela QSOFT: hipótese', {fontSize:13.4,color:dark});
setText('sh/z2xgf6to', '• Empresas que usam IA em várias áreas\n• Compradores: liderança, TI, FinOps e governança de IA\n• Usuários: admin da empresa, gestor e colaborador\n• Moderador: operador interno, com administração de empresas e acesso privilegiado auditado', {fontSize:13.7,color:dark});
setText('sh/mpozalcz', '• Desenvolvimento e manutenção da plataforma\n• Nuvem, banco, segurança e observabilidade\n• Qualidade e processamento de dados, implantação e suporte\n• Custos de provedores de IA, quando aplicáveis', {fontSize:11.2,color:dark});
setText('sh/8zqx4vq9', '• Assinatura SaaS por empresa: hipótese\n• Faixas por volume de usuários ou uso: hipótese\n• Implantação e integração como serviço: hipótese\nPreço, canal e disposição de pagamento ainda precisam de validação.', {fontSize:11.2,color:dark});
setText('sh/t0jyd0ru', 'Modelo comercial ainda é hipótese; funcionalidades e papéis refletem as decisões atuais do grupo.', {fontSize:11,color:muted});
setText('sh/6x8f2583', 'MAESTRO  |  BMC  |  20 OUT 2026', {fontSize:11,bold:true,color:muted,alignment:'right'});
presentation.slides.items[0].speakerNotes.text = `Este slide resume o modelo de negócio do MAESTRO sem tratar premissas comerciais como decisões já aprovadas.\n\nPROPOSTA DE VALOR\nO produto transforma dados corporativos de uso de IA em indicadores rastreáveis de adoção, volume, eficiência, custo, orçamento, política e segurança. O diferencial de experiência é acrescentar ao OLAP organizacional um perfil individual progressivo, inspirado na forma como serviços como Spotify resumem padrões de uso. O perfil é recalculado quando novos dados são processados; isso não promete atualização em tempo real.\n\nPAPÉIS\nO moderador é operador do MAESTRO. Administra empresas e usuários e acessa métricas de empresas somente por fluxo privilegiado e auditado. O admin da empresa administra os dados organizacionais de sua empresa, configura os pesos usados no ranking e consulta o escopo empresarial autorizado. O gestor acompanha um departamento e seu ranking. O colaborador consulta os próprios indicadores e seu perfil.\n\nPRODUTO NO MVP 1\nA base é um modelo analítico OLAP com tabela fato e dimensões. Os dados demonstrativos atuais são sintéticos. O fluxo de produto inclui ingestão/validação, cálculo no backend, API, BFF separado e frontend. O BFF encaminha as consultas e mantém metadados e escopo; não deve recalcular fórmulas nem ler tabelas/CSV diretamente.\n\nRELACIONAMENTO E CANAIS\nA plataforma web oferece experiências distintas por perfil. A importação de arquivos e o processamento dão suporte ao ciclo de dados disponível no MVP. Venda consultiva, assinatura, faixas por volume e serviços de implantação são hipóteses comerciais que ainda precisam de validação.\n\nFONTES\nModelo de negócio e decisões de escopo fornecidas pela equipe MAESTRO; requisitos atuais do projeto. A composição visual mantém a referência clássica do Business Model Canvas indicada pela equipe.`;

function addText(slide, name, text, x, y, w, h, style = {}) {
  const shape = slide.shapes.add({
    geometry: 'textbox', name,
    position: { left:x, top:y, width:w, height:h },
    fill: 'none',
    line: { style:'solid', fill:'none', width:0 },
  });
  shape.text = text;
  shape.text.style = {
    typeface: font,
    fontSize: 17,
    color: dark,
    alignment: 'left',
    verticalAlignment: 'top',
    autoFit: 'none',
    insets: 0,
    ...style,
  };
  return shape;
}
function addRule(slide, name, x, y, w, color = line, h = 1) {
  return slide.shapes.add({
    geometry:'rect', name,
    position:{left:x,top:y,width:w,height:h},
    fill:color,
    line:{style:'solid',fill:'none',width:0},
  });
}
function addHeader(slide, section, title, subtitle, page) {
  slide.background.fill = pale;
  addText(slide, `${section}-eyebrow`, 'MAESTRO  •  MODELO DE NEGÓCIO', 48, 24, 800, 20,
    {fontSize:13,bold:true,color:teal});
  addText(slide, `${section}-title`, title, 48, 48, 1160, 43,
    {fontSize:32,bold:true,color:navy});
  addText(slide, `${section}-subtitle`, subtitle, 50, 94, 1180, 30,
    {fontSize:16,color:muted});
  addRule(slide, `${section}-top-rule`, 48, 132, 1184, line, 1);
  addText(slide, `${section}-footer`, 'MAESTRO  |  MVP 1  |  20 OUT 2026', 930, 682, 302, 16,
    {fontSize:11,bold:true,color:muted,alignment:'right'});
}

// Slide 2: explain personas and the access boundaries behind the BMC.
const roles = presentation.slides.add({background:{fill:pale}});
addHeader(roles,'roles','Perfis, visões e regras de acesso','A mesma base analítica atende cada papel com dados limitados à sua responsabilidade.',2);
const roleBlocks = [
  {x:48,y:157,w:550,h:202,title:'Moderador do sistema',color:amber,text:'Administra empresas e usuários da plataforma, incluindo admins de empresa, gestores e colaboradores. Pode consultar métricas de empresas pelo fluxo privilegiado, com auditoria.'},
  {x:658,y:157,w:574,h:202,title:'Admin da empresa',color:teal,text:'Organiza usuários e departamentos da própria empresa, ajusta os pesos das métricas na escala Likert de 1 a 5, consulta a visão empresarial e o ranking autorizado e exporta CSV no seu escopo.'},
  {x:48,y:389,w:550,h:202,title:'Gestor do departamento',color:navy,text:'Está vinculado a um departamento. Consulta as métricas agregadas, acompanha seus membros, vê o ranking nominal e exporta CSV somente do próprio departamento.'},
  {x:658,y:389,w:574,h:202,title:'Colaborador',color:coral,text:'Consulta MET-01, MET-03 e MET-04 do próprio usuário e um perfil individual progressivo, inspirado no Spotify, que se atualiza conforme novos dados são processados. O MVP 1 não sugere ações.'},
];
for (const [i,b] of roleBlocks.entries()) {
  addRule(roles,`role-${i+1}-accent`,b.x,b.y,5,b.color,190);
  addText(roles,`role-${i+1}-title`,b.title,b.x+18,b.y,b.w-22,30,{fontSize:21,bold:true,color:navy});
  addRule(roles,`role-${i+1}-divider`,b.x+18,b.y+36,b.w-22,line,1);
  addText(roles,`role-${i+1}-body`,b.text,b.x+18,b.y+50,b.w-28,130,{fontSize:18,color:dark,lineSpacing:1.12});
}
addRule(roles,'roles-rule',48,617,1184,teal,2);
addText(roles,'roles-boundary','A API aplica as permissões no backend: colaborador = próprio usuário; gestor = departamento atribuído; admin da empresa = sua empresa; moderador = consulta privilegiada auditada.',48,631,1184,40,{fontSize:15.5,bold:true,color:navy});
roles.speakerNotes.text = `Este slide traduz as decisões de acesso por perfil.\n\n1. MODERADOR DO SISTEMA\nÉ uma persona operacional da QSOFT/MAESTRO, não o comprador típico. Tem CRUD de empresas e administra cadastros de usuários (admin da empresa, gestor e colaborador). A consulta de métricas de empresas ocorre somente pelo fluxo privilegiado e auditado. Demandas adicionais para “ajeitar o operacional” podem ser priorizadas em sprint futura.\n\n2. ADMIN DA EMPRESA\nAdministra cadastros e departamentos da própria empresa. Define relevância das métricas do ranking em escala Likert: 1 significa baixa relevância e 5 alta relevância. Também tem acesso às métricas agregadas da empresa, exportação CSV no escopo permitido e nomes do ranking autorizado.\n\n3. GESTOR\nCada gestor está associado a um departamento. Vê seus agregados e membros, além do ranking nominal do próprio departamento. Não consulta outros departamentos nem empresas diferentes.\n\n4. COLABORADOR\nVê somente suas métricas individuais autorizadas. A visão inicial definida para SUI-308 inclui chamadas de IA (MET-01), tokens por chamada (MET-03) e taxa de sucesso (MET-04), com unidades, períodos, cobertura e estados do dado. O perfil progressivo pode resumir dimensões de uso à medida que novos períodos são processados; não é uma pontuação de maturidade nem uma recomendação.\n\nREGRA TRANSVERSAL\nO escopo é imposto no backend e não depende da URL ou dos filtros do navegador. O admin geral não recebe um acesso irrestrito e informal: sua consulta entre empresas exige fluxo privilegiado e auditoria.`;

// Slide 3: map the complete metric universe and concrete MVP boundaries.
const scope = presentation.slides.add({background:{fill:pale}});
addHeader(scope,'scope','Métricas, dados e limites do MVP 1','O MVP demonstra um ciclo analítico completo com dados sintéticos e regras explícitas.',3);
addText(scope,'metrics-heading','Dez métricas do projeto',48,151,560,28,{fontSize:21,bold:true,color:navy});
addRule(scope,'metrics-rule',48,184,560,teal,2);
const metricColumns = [
  {x:48, title:'Uso e eficiência', body:'MET-01  Chamadas de IA\nMET-02  Taxa de usuários ativos\nMET-03  Tokens por chamada\nMET-04  Taxa de sucesso'},
  {x:333, title:'Custos e orçamento', body:'MET-05  Custo total de IA\nMET-06  Custo por chamada\nMET-07  Uso do orçamento\nMET-08  Composição do custo'},
];
for (let i=0;i<metricColumns.length;i++) {
 const c=metricColumns[i];
 addText(scope,`metric-group-${i+1}`,c.title,c.x,201,270,25,{fontSize:17.5,bold:true,color:teal});
 addText(scope,`metric-list-${i+1}`,c.body,c.x,235,270,145,{fontSize:16,color:dark,lineSpacing:1.17});
}
addText(scope,'metric-group-3','Governança e segurança',48,397,560,26,{fontSize:17.5,bold:true,color:teal});
addText(scope,'metric-list-3','MET-09  Uso fora da política\nMET-10  Eventos de segurança por 10 mil chamadas',48,431,560,60,{fontSize:16,color:dark,lineSpacing:1.15});
addText(scope,'flow-heading','Como o produto funciona',658,151,574,28,{fontSize:21,bold:true,color:navy});
addRule(scope,'flow-rule',658,184,574,coral,2);
addText(scope,'flow-body','Dados sintéticos em CSV → validação e processamento → modelo OLAP com tabela fato e dimensões → API de métricas → BFF separado → visões web por perfil.\n\nPeríodos: bimestral, trimestral e semestral, sempre comparados ao período anterior de mesma duração. Cada resultado preserva unidade, cobertura, período, estado e versão da fórmula.',658,201,574,140,{fontSize:16,color:dark,lineSpacing:1.12});
addText(scope,'ranking-heading','Ranking do departamento',658,358,574,28,{fontSize:19,bold:true,color:navy});
addRule(scope,'ranking-rule',658,390,574,amber,2);
addText(scope,'ranking-body','Métricas individuais do ranking: chamadas, tokens por chamada, sucesso e uso fora da política. A empresa define relevância (Likert 1–5); normalização é calculada dentro do departamento e período. O tamanho do ranking cresce em uma posição a cada 20 pessoas: Top 1 para 1–19, Top 2 para 20–39, Top 3 para 40–59. Nomes aparecem somente para admin e gestor autorizados.',658,406,574,160,{fontSize:15.5,color:dark,lineSpacing:1.1});
addRule(scope,'scope-limit-rule',48,548,1184,navy,2);
addText(scope,'scope-limit-heading','Fora do MVP 1',48,560,180,25,{fontSize:17,bold:true,color:navy});
addText(scope,'scope-limit-body','Recomendações e ações, missões e AI Credits, Maturity Score e ROI ficam fora desta entrega. Dados ausentes não viram zero; métrica sem base comparável aparece como inconclusiva ou sem dados.',227,558,1005,54,{fontSize:15,color:dark});
scope.speakerNotes.text = `Este slide detalha o escopo analítico e separa o que está no MVP 1 do que fica para depois.\n\nAS DEZ MÉTRICAS\nMET-01 Chamadas de IA: soma de request_count.\nMET-02 Taxa de usuários ativos: colaboradores ativos com uso no período dividido pela população ativa elegível, conforme contrato.\nMET-03 Tokens por chamada: total de tokens de entrada e saída dividido pelo total de chamadas; usar soma ponderada, não média simples de médias.\nMET-04 Taxa de sucesso: chamadas com status success dividido pelas chamadas totais.\nMET-05 Custo total de IA: total faturado em USD no período/escopo.\nMET-06 Custo por chamada: custo reconciliado dividido pelas chamadas do mesmo período e escopo.\nMET-07 Uso do orçamento: custo dividido pelo orçamento comparável, na mesma moeda/escopo.\nMET-08 Composição do custo: parcelas atribuíveis a ferramenta/modelo e custo não alocado; rateios informativos não alteram o total faturado.\nMET-09 Uso fora da política: chamadas não autorizadas segundo a regra de política aprovada, dividido pelas chamadas totais. Ausência de condição necessária segue a regra conservadora.\nMET-10 Eventos de segurança por 10 mil chamadas: eventos distintos por event_id dividido pelas chamadas e multiplicado por 10.000. Evento não significa incidente; sem incident_id não se deve fundir eventos.\n\nPERÍODOS E ESTADOS\nO projeto usa comparação bimestral, trimestral e semestral com o intervalo imediatamente anterior de mesma duração. O contrato de API deve alinhar esses períodos. A base demonstrativa é sintética; ela permite mostrar processamento, cálculo e visualização sem apresentar o resultado como evidência de produção de uma empresa real. Estados distintos: zero válido, fonte ausente, N/A (por exemplo, denominador zero) e cálculo inconclusivo.\n\nRANKING\nNo ranking acordado entram quatro métricas individuais: MET-01, MET-03, MET-04 e MET-09. As métricas monetárias e organizacionais não individualizáveis saíram do ranking por enquanto. O admin da empresa define pesos de relevância em Likert 1–5. As métricas são normalizadas usando média e desvio padrão dentro do mesmo departamento e período. Métricas com direção negativa são invertidas. A falta de dados não vira zero: a elegibilidade exige dados comparáveis, usando o mesmo conjunto de métricas para as pessoas elegíveis. O número de posições é dinâmico: N posições = piso((tamanho do departamento − 1) / 20) + 1. Um departamento com uma pessoa elegível exibe Top 1. Empates no corte mantêm posições compartilhadas, conforme a regra aprovada. Nomes são visíveis apenas ao admin da empresa e ao gestor autorizado.\n\nCUIDADO DE INTERPRETAÇÃO\nQuantidade de chamadas e tokens por chamada medem intensidade de uso, não produtividade por si sós. O ranking combina métricas escolhidas pela empresa e precisa manter direção e significado explícitos; não deve ser comunicado como avaliação de valor pessoal ou causalidade comprovada. A normalização só permite comparação contextual dentro do mesmo departamento e período.\n\nARQUITETURA\nAs fontes de dados entram no fluxo de processamento. O backend calcula indicadores segundo fórmulas versionadas; a API expõe os resultados; o BFF separado consolida/encaminha respostas para o frontend. Nenhuma fórmula deve ser recalculada pelo frontend/BFF e nenhum usuário pode ampliar escopo alterando parâmetros no browser.\n\nFORA DO MVP 1\nNão há recomendações, ações sugeridas, missões, AI Credits, Maturity Score ou ROI no MVP 1. O perfil individual é descritivo e evolutivo. Recomendações/ações e ROI ficam para incrementos futuros conforme decisões do grupo.`;

for (let j=0;j<presentation.slides.items.length;j++) {
 const slide=presentation.slides.items[j];
 const preview=await presentation.export({slide,format:'png',scale:1});
 await fs.writeFile(`${buildDir}/draft-slide-${String(j+1).padStart(2,'0')}.png`,new Uint8Array(await preview.arrayBuffer()));
 const layout=await slide.export({format:'layout'});
 await fs.writeFile(`${buildDir}/draft-slide-${String(j+1).padStart(2,'0')}.layout.json`,await layout.text());
}
const inspect=await presentation.inspect({kind:'slide,textbox,shape,notes',maxChars:30000});
await fs.writeFile(`${buildDir}/draft-inspect.ndjson`,inspect.ndjson);
const montage=await presentation.export({format:'webp',montage:true,scale:1});
await fs.writeFile(`${buildDir}/draft-montage.webp`,new Uint8Array(await montage.arrayBuffer()));
await (await PresentationFile.exportPptx(presentation)).save(`${buildDir}/candidate.pptx`);
console.log(`draft exported with ${presentation.slides.items.length} slides`);

