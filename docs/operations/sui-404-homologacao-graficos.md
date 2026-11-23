# SUI-404 — homologação do microlearning de gráficos

## Recorte entregue

O catálogo curado publicado na migration V44 é reutilizado nos três perfis:

| Perfil | Entrada | Lições de gráficos disponíveis |
| --- | --- | --- |
| Colaborador | `/colaborador/aprendizado` | ML-G01 e ML-G02, conforme o catálogo do titular |
| Gestor | `/gestor/aprendizado` | ML-G01, ML-G02 e ML-G03, conforme o catálogo do gestor |
| Admin da empresa | `/admin/aprendizado` | ML-G01 e ML-G03, conforme o catálogo do admin |

Cada lição mantém as quatro etapas — teoria, conceito, prática sintética e desafio
determinístico — já definidas no corpus curado. O backend escolhe o catálogo pelo
perfil autenticado e pela empresa do titular; o frontend não guarda progresso como
fonte de verdade.

O mapa completo de gráficos, leituras autorizadas e prioridades está em
`docs/product/graficos-microlearning.md`.

## Limites deliberados desta rodada

- Não foi criada uma lição por gráfico nem uma explicação dinâmica de eixo/unidade.
  O contrato da oferta não identifica qual componente visual foi selecionado, portanto
  inventar essa associação daria uma explicação potencialmente errada.
- O valor atual continua no gráfico autorizado da tela. Estados inconclusivos não são
  transformados em zero pela lição ou pelo catálogo.
- A oferta automática extra de ML-G01 para colaborador e admin permanece evolução.
  Nesta entrega as lições são acessíveis pelo catálogo e pelo mascote, respeitando as
  ofertas contextuais existentes.

## Roteiro de homologação visual

1. Entrar como colaborador e abrir **Praticar com o Maestro**; pedir ML-G02 e concluir
   a leitura de teoria, conceito, prática e desafio.
2. Entrar como gestor, na janela de análise autorizada, e abrir **Aprender com o
   Maestro**; confirmar que o catálogo e as ofertas não exibem dados individuais fora
   do painel.
3. Entrar como admin da empresa e abrir **Aprender com o Maestro**; pedir ML-G03 e
   confirmar a explicação da supressão de grupos pequenos.
4. Em cada perfil, abrir um estado inconclusivo já exibido pelo painel e confirmar que
   a interface o apresenta como inconclusivo, sem substituir por zero.

## Evidências técnicas

- `AprendizadoHttpTests#pedidoExplicitoUsaSomenteOCatalogoDoPerfilAutenticado`: pedido
  explícito permitido para colaborador, gestor e admin da empresa; outro catálogo e
  admin de plataforma são recusados.
- `CollaboratorLearning.test.tsx`, `ManagerLearning.test.tsx` e
  `AdminLearning.test.tsx`: cada jornada envia a tela correta ao backend e abre uma
  lição do catálogo permitido.

## Pendência de aceite

A validação visual pelos três perfis e a revisão do PO das lições priorizadas devem
ser registradas nesta seção antes de marcar a SUI-404 como concluída.

| Data | Revisor | Perfil/cena | Decisão |
| --- | --- | --- | --- |
| Pendente | PO | Colaborador, gestor e admin da empresa | Pendente |
