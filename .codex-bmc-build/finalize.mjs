import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { finalizePresentation } from 'file:///C:/Users/be_volpi/.codex/plugins/cache/openai-primary-runtime/presentations/26.1015.12040/skills/presentations/container_tools/artifact_tool_utils.mjs';
process.env.RUNTIME_NODE_MODULES='C:/Users/be_volpi/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules';
const workspaceDir='C:/Users/be_volpi/OneDrive/Documentos/GitHub/Projeto-Integrado-IV';
const SKILL_DIR='C:/Users/be_volpi/.codex/plugins/cache/openai-primary-runtime/presentations/26.1015.12040/skills/presentations';
const candidatePath=path.join(workspaceDir,'.codex-bmc-build/candidate.pptx');
const finalPath=path.join(workspaceDir,'artefatos/MAESTRO_Business_Model_Canvas_Atualizado.pptx');
const stagingDir=path.join(workspaceDir,'.codex-bmc-build/.codex-finalizer');
await import('node:fs/promises').then(fs=>fs.mkdir(stagingDir,{recursive:true}));
const result=await finalizePresentation({
  explicitTotalSlideCount:3,
  sourceTemplatePath:path.join(workspaceDir,'artefatos/MAESTRO_Business_Model_Canvas.pptx'),
  requiredTemplateReferenceSlides:[1],
  minimumTemplateCoverageRatio:1,
  workspaceDir,candidatePath,finalPath,
  pythonExecutable:'C:/Users/be_volpi/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe',
  integrityValidatorPath:path.join(SKILL_DIR,'container_tools/inspect_presentation_package_integrity.py'),
  layoutValidatorPath:path.join(SKILL_DIR,'container_tools/inspect_presentation_layout_geometry.py'),
  layoutArgs:['--expected-slide-size-emu','12192000,6858000','--validate-bullet-geometry','--validate-heading-fit'],
  fontPolicy:{basis:'reference',families:['Arial'],referencePath:path.join(workspaceDir,'artefatos/MAESTRO_Business_Model_Canvas.pptx'),referenceSha256:'5205e61430d14f90186e09061f8e51136e9e2eb4b57ae0df3e5aaf67525454cf'},
  verifyArtifactToolImport:true,
  receiptPath:path.join(stagingDir,'MAESTRO_Business_Model_Canvas_Atualizado.validation.json'),
});
console.log(JSON.stringify(result));




