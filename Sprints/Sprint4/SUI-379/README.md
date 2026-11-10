# SUI-379 — Oportunidades de processo

O piloto usa o pacote sintético SUI-378 v1.1.0 e regras determinísticas sui379-diagnostico-1.0.0. A análise calcula evidências reais sobre os eventos sintéticos. As propostas são experimentos para avaliação humana. A escolha de avaliar ou rejeitar fica na sessão da tela.

## Reproduzir a importação

Na raiz do repositório, com Python 3.10 ou posterior:

    python Sprints/Sprint4/SUI-379/importar_base.py Sprints/Sprint4/SUI-378/SUI378_ENTREGA_COMPLETA_v1.1.0.zip backend/src/main/resources/processos/sui378-v1.1.0.json.gz

O importador limita a leitura de cada entrada, confere o hash do manifesto aprovado para a versão e verifica os hashes do plano, catálogo e log antes de ler os dados. Valida sequência e duração, preservando nulos. O recurso privado e comprimido entra no JAR. As referências de calibração e avaliação ficam no pacote original, separadas da entrada do motor. Nenhum evento é gravado nas tabelas de negócio.

## Homologação e interface

1. Use um banco isolado e habilite o perfil Spring homologacao além do perfil do datasource. O piloto consulta apenas empresas marcadas em demo_tenants no banco de homologação.
2. Prepare C01, C05 e C09 como tenants sintéticos e vincule um usuário ativo TENANT_ADMIN a cada um. A carga anterior da SUI-377 prepara somente C01. Preserve credenciais e vínculos locais e confirme o marcador de demonstração antes de abrir a tela.
3. Entre em sessões separadas e abra Análises → Oportunidades de processo. C01 demonstra repetição predominante. C05 demonstra repetição parcial com rota especializada. C09 demonstra abstenção. As escolhas em Ação proposta são locais à sessão.
4. A API usa GET /api/v1/empresas/{empresaId}/processos/{processoId}/diagnostico. O BFF consulta PROC-001, o processo presente no catálogo, e deriva a empresa da sessão. A API valida a identidade e o vínculo vigente. O BFF preserva o 404 quando o piloto está desabilitado. A tela distingue indisponibilidade do piloto de falha na consulta. Não há filtros, séries temporais ou endpoint de decisão. Consulte o [OpenAPI](../../../backend/src/main/resources/static/openapi/diagnostico-processos-v1.yaml).

## Critérios de análise

- A unidade é o caso identificado por empresa e processo. A ordem de etapas vem da sequência registrada. Uma sequência válida tem atividade em todos os eventos e os papéis de processo vêm da fonte. Um caso com duração válida tem início e fim em todos os eventos. A tela exibe ambos os denominadores.
- O mínimo de dez se aplica aos casos disponíveis na partição e aos casos com a evidência necessária para a conclusão. Uma amostra com menos de dez sequências válidas não produz contagens de repetição, exceções ou variantes. Zero significa que o padrão foi procurado em uma amostra elegível e não apareceu. Duração ausente fica nula no recurso, e o piloto não estima tempo nem esforço.
- Uma atividade repetida pelo mesmo papel conta uma vez por caso. Repetição predominante significa mais da metade dos casos válidos. Repetição em até metade dos casos é parcial. A presença da atividade Encaminhar para análise especializada identifica a rota excepcional neste processo. As variantes agrupam a sequência completa de pares atividade/papel e preservam as exceções.
- Repetição entre papéis é relatada separadamente como possível dupla conferência. A proposta preserva as conferências e a aprovação humana. Uma proposta descreve hipótese, experimento, métrica de avaliação e restrição. Os dados sintéticos não demonstram economia, esforço humano ou produtividade.
- A demonstração usa a amostra completa. Os testes usam as partições de calibração e avaliação separadamente. Em EVAL-005, a sequência permite observar ausência de repetição e a cobertura temporal é zero, pois nenhum caso tem todos os timestamps. A ausência de duração não invalida a conclusão de sequência. As referências permanecem pendentes de revisão de domínio.

## Segurança

O piloto autoriza por empresa e função no backend, exige a marca sintética, projeta apenas os campos agregados e usa Cache-Control no-store. Os valores da base entram como dados validados e saem como texto renderizado pelo React. O BFF usa o timeout existente e a análise recebe somente o recorte do recurso fixo. O motor não envia dados a provedores, consome zero tokens e não possui comandos de alteração do processo. A avaliação cobre autorização por objeto e função, exposição de propriedades e consumo de recursos no [OWASP API Security Top 10 — 2023](https://api-security.owasp.org/editions/2023/en/0x11-t10/). [OWASP Top 10 para LLMs — 2025](https://genai.owasp.org/llm-top-10/) foi usado para delimitar injeção de prompt, exposição de dados, agência excessiva e consumo em uma eventual extensão com LLM.
