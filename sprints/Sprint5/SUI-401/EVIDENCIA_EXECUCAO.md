# Evidência de execução — SUI-401

Data da execução: 23/11/2026. Ambiente: PostgreSQL Docker local, tenant sintético
C01. A fixture está versionada em
`scripts/environment/sui401-profile-refresh-demo.sql` e pode ser reaplicada com
`scripts/environment/Apply-Sui401ProfileDemo.ps1`.

## Janela publicada

- Período de referência: **outubro/2026**.
- Janela completa: **01/08/2026 a 31/10/2026**.
- Eventos sintéticos adicionados: **12.501**; a fixture é aditiva e idempotente.
- Painel avaliado: **363 colaboradores**; 336 elegíveis e 27 vínculos inativos
  sem data efetiva, mantidos sem perfil.
- Versão do modelo: `sui376-eixos-2.0.0`; nenhum retreino ou mudança de features.
- Cortes publicados para ambos os eixos: `COHORT_NATURAL_BREAK`, calculados sobre
  336 elegíveis (coorte acima do mínimo de 30).
- Distribuição de outubro: ER 80, EL 85, BR 85, BL 86.
- Publicação: **363 snapshots e 2 cortes** inseridos em uma única transação.

## Comparação e leitura correta

Entre julho e outubro, 274 pessoas tinham perfil nos dois períodos; 209 mudaram
de sigla. Isso acontece porque a carga sintética de agosto a outubro foi
construída para demonstrar os quatro padrões e porque os cortes são relativos à
coorte de cada período. O número não demonstra que pessoas reais mudariam com
essa frequência, nem indica melhora ou piora.

Outubro não tem registro `INSUFFICIENT_HISTORY`: todas as pessoas ativas atuais
já tinham vínculo desde antes do início da janela. O estado continua coberto no
histórico publicado: julho tem 4 pessoas nesse estado; a SUI-374 também conserva
o caso histórico de uma pessoa sem janela observável que passa a ser elegível
quando completa o histórico. Assim, o estado é demonstrável sem inventar uma
classificação para alguém na janela nova.

## Integridade observada

- A tabela anterior, inclusive julho/2026, permaneceu preservada.
- Nenhum perfil ou corte existente foi atualizado; o novo período foi inserido
  pela chave `(empresa, colaborador, período, versão do modelo)`.
- As contagens e as duas fronteiras de outubro foram consultadas após o commit.
- A fixture foi marcada como sintética; IDs não são features. As únicas features
  do modelo continuam sendo tokens por pedido e dias ativos em três meses.
- A fixture não prova validade do modelo em dados reais nem autoriza uso em
  produção com outros tenants.
- O gerador sintético usa o sufixo do ID somente para escolher, de modo
  determinístico, os padrões artificiais de eventos. O ID não compõe a matriz
  de features da inferência.

## Reprodução dos testes do contrato local

```powershell
python -m unittest discover -s Sprints/Sprint5/SUI-401/tests -v
```

Resultado na execução: **4 testes aprovados**, incluindo janela incompleta,
hash alterado, estado inelegível sem perfil e SQL transacional/imutável.
