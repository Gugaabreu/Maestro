-- SUI-391. Variantes publicadas em 22/11/2026 para a demonstração.
-- Executar somente no banco de demonstração, depois do Flyway V46, com psql -v ON_ERROR_STOP=1.
BEGIN;

CREATE TEMP TABLE sui391_variantes_demo (LIKE learning_lessons) ON COMMIT DROP;

INSERT INTO sui391_variantes_demo (
    lesson_id, technique_id, role, theory, concept, practice, challenge_statement,
    corpus_version, origin, model, trace_id, generated_at
) VALUES
-- ML-P01 · Colaborador
(
    '1245f715-4d40-46fc-a419-f8803182b90e',
    'c24691bd-fc77-58e1-a278-d063a09ab81c',
    'COLLABORATOR',
    $teoria$Antes de usar IA, confira a política da empresa e envie apenas a informação necessária a uma tarefa autorizada. Nomes, contatos e números de documentos podem identificar pessoas, inclusive quando combinados com outros detalhes.$teoria$,
    $conceito$Ao praticar, substitua dados de pessoas por marcadores sintéticos e mantenha só a estrutura do pedido. Trocar o nome é insuficiente se a mensagem, o anexo ou outros detalhes ainda permitirem identificar alguém.$conceito$,
    $pratica$Antes:
Resuma este atendimento com todos os dados do cadastro anexado.

Depois:
Resuma a solicitação de [CLIENTE_FICTICIO] a partir de um exemplo sintético. Use duas frases, omita identificadores e indique quando uma informação não estiver disponível.$pratica$,
    $desafio$Reescreva o pedido em um prompt curto para resumir uma solicitação de [CLIENTE_FICTICIO]. Use o marcador e inclua as instruções 'somente dados fictícios' e 'duas frases'. Use somente o exemplo sintético e siga a política da empresa.$desafio$,
    '2026-11-21.1',
    'GERADA',
    'gpt-4o-mini-2024-07-18',
    'eef10243-d87d-446a-ac0d-fc32ee910387',
    '2026-11-22 11:42:49.404449-03'
),
-- ML-I02 · Administrador da empresa
(
    'd69823a8-34b7-485a-a557-5818a696554f',
    'a0eaba84-f460-554f-bab2-ff932cc96b15',
    'TENANT_ADMIN',
    $teoria$Um alerta de orçamento mostra quanto do limite da competência já foi consumido. No Maestro, o aviso começa em 70% e o nível crítico em 90%. Confira o percentual, a competência e quantos dias faltam para avaliar a urgência.$teoria$,
    $conceito$Separe evidência, hipótese e verificação. Volume maior de chamadas, maior participação de modelos caros e tentativas repetidas com custo registrado são hipóteses diferentes. Compare métricas de períodos equivalentes e confira a cobertura antes de atribuir uma causa.$conceito$,
    $pratica$Antes:
O alerta de [ORCAMENTO_FICTICIO] mostra 92% no dia 10. Suspender todos os acessos agora.

Depois:
Na tela de Alertas, confirme a competência e a evidência de 92%. Em Métricas, compare volume, participação de modelos mais caros e tentativas repetidas com custo registrado. Manter o plano e acompanhar preserva o trabalho, com o risco de superar o limite. Testar um ajuste pontual pode reduzir a pressão, com o risco de afetar tarefas legítimas. A decisão continua com a equipe.$pratica$,
    $desafio$O alerta de [ORCAMENTO_FICTICIO] mostra 92% consumido no dia 10. Escreva três linhas identificadas por evidência, hipótese e verificação. Na evidência, indique 92% e crítico. Na hipótese, escolha volume, modelo ou tentativas. Na verificação, diga o que compararia em Métricas ou Alertas. Use somente o cenário fictício.$desafio$,
    '2026-11-21.1',
    'GERADA',
    'gpt-4o-mini-2024-07-18',
    '2d4223de-a389-40b9-b54c-efe446f2a1bc',
    '2026-11-22 11:42:59.337664-03'
);

-- A prática contém quebras de linha. Padronize o snapshot antes de inserir.
UPDATE sui391_variantes_demo
SET practice = replace(practice, E'\r\n', E'\n');

DO $validar_corpus$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM sui391_variantes_demo variante
        WHERE NOT EXISTS (
            SELECT 1
            FROM learning_techniques tecnica
            JOIN learning_lessons curada
              ON curada.technique_id = tecnica.technique_id
             AND curada.corpus_version = tecnica.corpus_version
            WHERE tecnica.technique_id = variante.technique_id
              AND tecnica.corpus_version = variante.corpus_version
              AND tecnica.active
              AND curada.role = variante.role
              AND curada.origin = 'CURADA'
        )
    ) THEN
        RAISE EXCEPTION 'SUI-391: a fonte curada esperada está ausente ou a versão do corpus está inativa';
    END IF;
END;
$validar_corpus$;

INSERT INTO learning_lessons (
    lesson_id, technique_id, role, theory, concept, practice, challenge_statement,
    corpus_version, origin, model, trace_id, generated_at
)
SELECT lesson_id, technique_id, role, theory, concept, practice, challenge_statement,
       corpus_version, origin, model, trace_id, generated_at
FROM sui391_variantes_demo
ON CONFLICT (technique_id, role, origin, corpus_version) DO NOTHING;

DO $verificar_variantes$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM sui391_variantes_demo esperada
        LEFT JOIN learning_lessons salva
          ON salva.technique_id = esperada.technique_id
         AND salva.role = esperada.role
         AND salva.origin = esperada.origin
         AND salva.corpus_version = esperada.corpus_version
        WHERE (to_jsonb(salva) - 'practice') IS DISTINCT FROM (to_jsonb(esperada) - 'practice')
           OR replace(salva.practice, E'\r\n', E'\n') IS DISTINCT FROM esperada.practice
    ) THEN
        RAISE EXCEPTION 'SUI-391: existe uma variante diferente da exportação da demo';
    END IF;
END;
$verificar_variantes$;

COMMIT;
