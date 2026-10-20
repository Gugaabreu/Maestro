import fs from 'node:fs/promises';
import { FileBlob, PresentationFile } from 'file:///C:/Users/be_volpi/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules/@oai/artifact-tool/dist/artifact_tool.mjs';
const input='C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/artefatos/MAESTRO_Business_Model_Canvas_Atualizado.pptx';
const out='C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV/.codex-bmc-build';
const p=await PresentationFile.importPptx(await FileBlob.load(input));
console.log(`final slides=${p.slides.items.length}`);
for(let i=0;i<p.slides.items.length;i++){
 const blob=await p.export({slide:p.slides.items[i],format:'png',scale:1});
 await fs.writeFile(`${out}/final-slide-${String(i+1).padStart(2,'0')}.png`,new Uint8Array(await blob.arrayBuffer()));
}
const check=await p.inspect({kind:'slide,textbox,notes',maxChars:30000});
await fs.writeFile(`${out}/final-inspect.ndjson`,check.ndjson);
