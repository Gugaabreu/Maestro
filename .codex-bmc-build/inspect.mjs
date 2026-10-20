import fs from 'node:fs/promises';
import { FileBlob, PresentationFile } from 'file:///C:/Users/be_volpi/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/@oai/artifact-tool/dist/artifact_tool.mjs';
const input = 'C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/artefatos/MAESTRO_Business_Model_Canvas.pptx';
const out = 'C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/.codex-bmc-build';
const p = await PresentationFile.importPptx(await FileBlob.load(input));
console.log('SLIDES',p.slides.items.length);
console.log('MASTERS',p.masters.items.length);
const i=await p.inspect({kind:'slide,textbox,shape,image,table,chart,notes,layout',maxChars:30000});
console.log(i.ndjson);
for (let j=0;j<p.slides.items.length;j++) {
 const blob=await p.export({slide:p.slides.items[j],format:'png',scale:1});
 await fs.writeFile(`${out}/source-slide-${String(j+1).padStart(2,'0')}.png`,new Uint8Array(await blob.arrayBuffer()));
}
const montage=await p.export({format:'webp',montage:true,scale:1});
await fs.writeFile(`${out}/source-montage.webp`,new Uint8Array(await montage.arrayBuffer()));
