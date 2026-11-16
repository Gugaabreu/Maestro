import fs from 'node:fs/promises';
const { Presentation, PresentationFile } = await import('file:///C:/Program%20Files/WindowsApps/OpenAI.CodexPrimaryRuntime.v26-1110-973-0_26.1110.973.0_x64__3k8sg7r9htsxt/dependencies/node/node_modules/@oai/artifact-tool/dist/artifact_tool.mjs');

const out = 'C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/output/MAESTRO_DemoDay_2026.pptx';
const p = Presentation.create({slideSize:{width:1280,height:720}});
const C={ink:'#063B38',deep:'#003B36',teal:'#087E78',lime:'#D8E8B5',orange:'#F04A2D',amber:'#F5B52E',paper:'#F2F2F1',white:'#FFFFFF',muted:'#54716F',line:'#C7D7D3'};
function shape(s,geom,x,y,w,h,fill='none',line='none'){return s.shapes.add({geometry:geom,position:{left:x,top:y,width:w,height:h},fill,line:{style:'solid',fill:line,width:line==='none'?0:1}})}
function txt(s,text,x,y,w,h,size=24,color=C.ink,bold=false,font='Aptos'){const a=shape(s,'textbox',x,y,w,h);a.text=text;a.text.style={fontFamily:font,fontSize:size,color,bold,wrap:true};return a}
function base(n,title,sub){const s=p.slides.add();s.background.fill=C.paper;txt(s,'MAESTRO  /  DEMODAY 2026',56,30,800,22,14,C.teal,true);txt(s,String(n).padStart(2,'0'),1170,30,50,24,14,C.muted,true);txt(s,title,56,83,1160,66,38,C.ink,true);if(sub)txt(s,sub,58,151,1120,44,19,C.muted);shape(s,'rect',56,680,1168,1,C.line);txt(s,'Governança de IA para decisões organizacionais',56,687,900,20,11,C.muted);return s}
// Cover
{
 const s=p.slides.add();s.background.fill=C.deep;
 shape(s,'ellipse',844,75,390,390,C.teal);shape(s,'ellipse',930,160,220,220,C.amber);shape(s,'ellipse',996,226,88,88,C.deep);
 txt(s,'MAESTRO.',68,48,380,46,28,C.white,true);txt(s,'Governança de IA\nque transforma uso em decisão',68,198,730,160,48,C.white,true);
 txt(s,'Projeto Integrado IV  ·  Ananditos  ·  parceria com QSOFT',72,408,760,36,20,'#C7E5DE');
 txt(s,'DEMODAY 2026',72,620,350,26,14,C.amber,true);
}
// Problem
{
 const s=base(2,'O uso de IA cresceu. A visibilidade não acompanhou.','A empresa precisa entender adoção, custo e risco com evidências comparáveis.');
 txt(s,'Uso disperso',90,270,310,42,29,C.ink,true);txt(s,'Ferramentas e registros em fontes diferentes dificultam uma leitura comum.',90,320,310,105,19,C.muted);
 txt(s,'Governança fragmentada',485,270,330,42,29,C.ink,true);txt(s,'Sem contexto organizacional, volume de chamadas não explica onde agir.',485,320,320,105,19,C.muted);
 txt(s,'Decisão tardia',895,270,300,42,29,C.ink,true);txt(s,'O admin e o gestor precisam localizar práticas recorrentes, custo e exposição.',895,320,300,105,19,C.muted);
 shape(s,'rect',92,470,1080,3,C.teal);[210,640,1050].forEach(x=>shape(s,'ellipse',x,458,26,26,C.amber));
 txt(s,'MAESTRO conecta o registro de uso às pessoas, áreas e regras da empresa.',92,535,1050,70,27,C.deep,true);
}
// Product
{
 const s=base(3,'Uma plataforma para acompanhar e orientar o uso de IA','Um fluxo integrado entre ingestão, regras de negócio, APIs e dashboards por perfil.');
 const items=[['01','Registrar','Consumos e metadados de uso'],['02','Contextualizar','Empresa, departamento, perfil e política'],['03','Analisar','Indicadores agregados e históricos'],['04','Decidir','Visões para admin, gestor e colaborador']];
 items.forEach((it,i)=>{let x=72+i*300;shape(s,'rect',x,278,240,4,i===3?C.orange:C.teal);txt(s,it[0],x,236,80,30,16,C.orange,true);txt(s,it[1],x,302,240,40,25,C.ink,true);txt(s,it[2],x,355,240,96,17,C.muted);});
 txt(s,'Indicadores preservam definição, unidade, período, fonte e cobertura para ajudar a interpretar os resultados.',74,520,1070,72,21,C.deep,true);
}
// Personas
{
 const s=base(4,'Três perfis. Três decisões diferentes.','A navegação e o nível de detalhe acompanham a responsabilidade de cada pessoa.');
 const cols=[['COLABORADOR','Como estou usando IA?','Uso individual, tendências de tokens, calendário, palavras frequentes e modelos/ferramentas.'],['GESTOR','O que acontece na minha equipe?','Adoção, tokens estimados, uso fora da política, métricas do departamento, detalhes e ranking.'],['ADMINISTRADOR','Onde a empresa deve agir?','Síntese corporativa, custos e riscos, governança e oportunidades por recorrência.']];
 cols.forEach((c,i)=>{let x=75+i*400;txt(s,c[0],x,255,340,24,14,C.teal,true);txt(s,c[1],x,302,340,78,27,C.ink,true);txt(s,c[2],x,397,330,150,18,C.muted);});
}
// Decisions metrics
{
 const s=base(5,'Indicadores com contexto, não números soltos','As leituras principais ajudam a localizar adoção, consumo e exposição.');
 const stats=[['ADOÇÃO DE IA','Percentual de colaboradores ativos com uso no período.'],['TOKENS ESTIMADOS','Soma calculada a partir das chamadas e dos tokens registrados.'],['USO FORA DA POLÍTICA','Parcela de chamadas classificadas fora da regra vigente.']];
 stats.forEach((a,i)=>{let y=245+i*125;txt(s,String(i+1).padStart(2,'0'),72,y,65,34,17,C.orange,true);txt(s,a[0],160,y,340,32,20,C.ink,true);txt(s,a[1],530,y,610,50,19,C.muted);shape(s,'rect',160,y+64,950,1,C.line);});
 txt(s,'A interface separa “zero” de “inconclusivo” quando a cobertura ou a evidência não permite calcular.',160,635,980,26,16,C.teal,true);
}
// Features dashboard
{
 const s=base(6,'Dashboards que apoiam uma ação concreta','Admin e gestor exploram comparações por período, equipe, modelo e risco.');
 txt(s,'Uso e adoção',76,240,360,38,26,C.ink,true);txt(s,'Séries mensais de chamadas e tokens; adoção departamental atual e histórica, quando há histórico de vínculos.',76,292,450,108,18,C.muted);
 txt(s,'Custos e modelos',660,240,390,38,26,C.ink,true);txt(s,'Orçado x executado por mês; concentração de chamadas e custo estimado por modelo; gasto estimado por colaborador quando o catálogo tem preço.',660,292,490,125,18,C.muted);
 txt(s,'Segurança e qualidade',76,454,420,38,26,C.ink,true);txt(s,'Eventos de segurança e utilidade das respostas mostram cobertura e limitações junto do resultado.',76,506,455,90,18,C.muted);
 txt(s,'Detalhes por equipe',660,454,430,38,26,C.ink,true);txt(s,'Ranking contextualizado e gráficos de tokens, calendário, treemap de modelos e falhas, conforme dados disponíveis.',660,506,490,90,18,C.muted);
}
// Agent and ML
{
 const s=base(7,'Recomendações com evidência; perfis com limites claros','O sistema entrega sinais para avaliação humana, sem automatizar decisões corporativas.');
 txt(s,'AGENTE DO ADMINISTRADOR',76,245,420,28,15,C.orange,true);txt(s,'A recorrência é observada por contexto',76,285,500,62,27,C.ink,true);txt(s,'O motor determinístico agrupa chamadas permitidas e bem-sucedidas por projeto e aplicação. Ao alcançar 10 chamadas no mês, exibe uma oportunidade para o admin avaliar uma Skill corporativa.',76,357,505,145,18,C.muted);
 txt(s,'MODELO DE PERFIL',670,245,390,28,15,C.teal,true);txt(s,'Classificação apoia a leitura individual',670,285,520,62,27,C.ink,true);txt(s,'Gestor e colaborador veem o perfil de uso atribuído pelo modelo de ML com os limites de cobertura e disponibilidade. A classificação não equivale a nota de produtividade.',670,357,505,145,18,C.muted);
 txt(s,'Sem prompts ou respostas nas evidências públicas. Ausência de dados gera estado explícito, não recomendação inventada.',76,565,1100,62,18,C.deep,true);
}
// Architecture
{
 const s=base(8,'Tecnologias e arquitetura do MVP','Separação entre interface, composição das APIs, regras de negócio e persistência.');
 const stack=[['Interface','React · TypeScript · Tailwind CSS'],['Composição','BFF Node.js para dashboards e sessão'],['Backend','Java 25 · Spring Boot · Spring Modulith · API REST'],['Dados','PostgreSQL · JPA/Hibernate · Flyway'],['Análises','Python para ETL e analytics'],['Execução','Docker Compose para ambiente local']];
 stack.forEach((r,i)=>{let y=220+i*67;txt(s,r[0],80,y,240,32,19,C.teal,true);txt(s,r[1],360,y,800,35,21,C.ink);shape(s,'rect',80,y+43,1080,1,C.line);});
 txt(s,'Segurança: JWT, RBAC e escopo multiempresa aplicado às consultas.',80,638,1070,26,16,C.deep,true);
}
// Scope / status
{
 const s=base(9,'O que a demonstração prova e o que segue evoluindo','A apresentação diferencia capacidades disponíveis, estimativas e próximos incrementos.');
 txt(s,'IMPLEMENTADO / DOCUMENTADO',80,234,495,30,15,C.teal,true);txt(s,'Autenticação e perfis; isolamento multiempresa; ingestão CSV rastreável; consultas de consumo; dashboards por papel; indicadores e API de recorrência com limiar 10.',80,282,500,155,19,C.ink);
 txt(s,'EM EVOLUÇÃO',680,234,400,30,15,C.orange,true);txt(s,'Cobertura histórica depende dos dados carregados. Custos usam preços cadastrados e podem ser estimados. Recomendações aguardam avaliação humana. Extensões analíticas e integrações adicionais seguem no backlog.',680,282,500,175,19,C.ink);
 txt(s,'A base demonstra a jornada de governança e deixa explícito quando a evidência ainda não sustenta uma conclusão.',80,525,1080,70,25,C.deep,true);
}
// Close
{
 const s=p.slides.add();s.background.fill=C.deep;txt(s,'MAESTRO.',68,48,360,45,28,C.white,true);txt(s,'Governança começa\ncom uma leitura confiável.',68,190,850,150,46,C.white,true);txt(s,'Projeto Integrado IV  ·  Ananditos  ·  QSOFT',72,410,760,35,20,'#C7E5DE');txt(s,'OBRIGADA',72,620,320,28,15,C.amber,true);shape(s,'ellipse',1000,260,145,145,C.orange);shape(s,'ellipse',1047,307,50,50,C.amber);
}
await fs.mkdir('C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/output',{recursive:true});
await (await PresentationFile.exportPptx(p)).save(out);
console.log(out);
