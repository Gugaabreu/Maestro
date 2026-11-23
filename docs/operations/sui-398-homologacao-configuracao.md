# SUI-398 — Homologação da configuração de recorrência

## Escopo

A tela **Configurações** permite ao administrador da empresa consultar e alterar o
limiar de repetições que ativa oportunidades do agente. A simulação usa o mês
selecionado nas análises e não grava nenhuma mudança.

## Pré-condições da demonstração

- Ambiente local de homologação com a base sintética C01.
- Conta `TENANT_ADMIN` da C01: `admin.demo@nexocode.local`.
- Mês de referência `2026-07`, que contém contextos elegíveis.
- Variável local `AUTH_BOOTSTRAP_ADMIN_PASSWORD` configurada. A carga de demonstração
  atribui essa senha à conta administrativa da C01; o valor não é versionado.

## Roteiro de aceite

| Cena | Resultado esperado |
| --- | --- |
| Abrir Configurações | A tela mostra o limiar vigente e informa se ele é padrão ou configurado. |
| Alterar limiar candidato | A simulação informa contextos ativados e chamadas envolvidas, sem salvar. |
| Dados econômicos incompletos | A tela informa indisponibilidade; nenhum valor ausente aparece como zero. |
| Salvar configuração | A confirmação mostra o novo limiar e a tela de Recomendações passa a usá-lo ao ser aberta novamente. |
| Isolamento | Somente o administrador da empresa autenticada pode consultar ou alterar a configuração. |

## Evidências técnicas

- `RecurrenceThresholdSettings.test.tsx`: sete cenários de carregamento, erro, validação, simulação e gravação.
- `e2e/sui398-limiar.spec.ts`: altera o limiar da C01 em julho/2026, verifica a lista de oportunidades e restaura o padrão com Bearer da sessão.
- A simulação não calcula a fórmula no navegador; usa o contrato do backend.
- Em 23/11/2026, o `PUT` da configuração foi executado no ambiente local com o administrador real da C01, limiar `25` e premissas econômicas ausentes. A resposta foi `200`; o `GET` subsequente retornou `minimoChamadas: 25`, `configurado: true` e as duas premissas como ausentes, confirmando a persistência do limiar nesse caminho.

## Aceite humano

| Data | Revisor | Perfil/cena | Decisão |
| --- | --- | --- | --- |
| Pendente | PO | Administrador da C01, configuração e simulação | Pendente |

## Limites conhecidos

- A projeção financeira não representa economia realizada.
- Sem preços ou tokens completos no catálogo, o custo estimado permanece indisponível.
