# ADR-003 — PostgreSQL como banco de dados principal

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 26/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Rodrigo Neiland e Equipe Ananditos |
| Escopo | Persistência principal do MVP |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

A plataforma trabalhará com dados estruturados e relacionados, incluindo:

* empresas;
* departamentos;
* colaboradores;
* perfis de acesso;
* ferramentas e modelos de IA;
* registros de utilização;
* custos e orçamentos;
* treinamentos;
* eventos de segurança;
* indicadores;
* AI Credits;
* histórico de alterações.

Esses dados possuem relacionamentos, regras de integridade e necessidade de consultas agregadas para geração de dashboards.

A aplicação também precisa impedir que dados de uma empresa sejam visualizados por usuários de outra empresa.

## Direcionadores da decisão

* Dados fortemente relacionados e necessidade de integridade referencial.
* Transações para operações de negócio e auditoria.
* Consultas agregadas para dashboards, custos, ROI e maturidade.
* Acesso tanto pela API Spring Boot quanto pelo pipeline Python.
* Separação lógica dos dados de diferentes empresas.

## Decisão

O PostgreSQL será utilizado como banco de dados relacional principal.

No MVP, todas as empresas utilizarão a mesma instância e o mesmo banco, com separação lógica dos dados por meio de identificadores como `company_id`.

As tabelas corporativas deverão possuir relacionamento direto ou indireto com uma empresa. Toda consulta de negócio deverá considerar a empresa do usuário autenticado.

O banco será compartilhado fisicamente entre os módulos, mas cada tabela deverá possuir um módulo responsável por sua manutenção.

Alterações estruturais no banco deverão ser realizadas por migrations versionadas. Recomenda-se o uso do Flyway.

## Alternativas consideradas

### MySQL

Atenderia aos requisitos relacionais, mas o PostgreSQL oferece recursos avançados de consulta, integridade e tipos de dados, além de boa integração com Spring Boot e ferramentas analíticas.

### MongoDB

Não escolhido porque os dados possuem muitos relacionamentos e exigem integridade referencial e consultas agregadas consistentes.

### Um banco de dados separado por módulo

Não escolhido para o MVP porque aumentaria a complexidade de configuração, transações, backup e implantação.

### Um banco separado para cada empresa

Ofereceria maior isolamento, mas aumentaria significativamente a complexidade operacional do MVP.

## Justificativa técnica e de negócio

PostgreSQL atende às relações, transações e consultas agregadas do domínio e possui integração madura com Java e Python. Um banco físico compartilhado reduz o esforço operacional do MVP, enquanto `company_id`, autorização e propriedade modular das tabelas preservam o isolamento lógico necessário.

Para o negócio, a escolha utiliza tecnologia livre, amplamente suportada e capaz de sustentar indicadores e auditoria sem introduzir múltiplos bancos no primeiro ciclo.

## Consequências

### Positivas

* integridade referencial;
* suporte a transações;
* consultas analíticas e agregações;
* tecnologia gratuita e amplamente utilizada;
* integração com Spring Data JPA;
* facilidade de utilização pelo Python;
* possibilidade de crescimento futuro.

### Negativas e trade-offs

* o isolamento entre empresas dependerá de regras corretas na aplicação;
* consultas sem filtro de empresa podem causar exposição indevida de dados;
* o compartilhamento físico cria acoplamento no banco;
* migrations precisarão ser coordenadas;
* consultas analíticas pesadas poderão afetar a API.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Consulta sem filtro expor dados de outra empresa | Alto | Aplicar contexto obrigatório de empresa, testes de isolamento e revisão de consultas. |
| Módulos acessarem tabelas de outros módulos | Alto | Definir propriedade lógica e expor dados por serviços ou interfaces públicas. |
| Processamento analítico degradar a API | Médio | Executar em lote, controlar horários, otimizar consultas e monitorar o banco. |
| Migration incompatível ou irreversível | Alto | Versionar migrations, testar em ambiente de homologação e planejar rollback. |
| Credenciais expostas no repositório | Alto | Utilizar variáveis de ambiente ou cofre de segredos e manter exemplos sem valores. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | O banco permanece interno e não aparece neste nível. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Define PostgreSQL para o container Banco de Dados e as relações SQL com API e Analytics. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Representa banco físico compartilhado com propriedade lógica e repositórios privados por módulo. |

## Critérios de conformidade

* Toda tabela corporativa deverá estar associada a uma empresa.
* Consultas deverão filtrar os dados pela empresa autenticada.
* Chaves estrangeiras deverão ser utilizadas quando aplicável.
* Senhas não poderão ser armazenadas em texto puro.
* Mudanças estruturais deverão possuir migrations versionadas.
* Cada tabela deverá possuir um módulo proprietário definido.
* Credenciais do banco não poderão ser adicionadas ao Git.
* H2, quando utilizado em testes ou protótipos locais, não substituirá o PostgreSQL como banco do MVP.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 26/08/2026 | 0.1 | Rodrigo Neiland | Não registrado | Registro inicial |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | PostgreSQL confirmado para o MVP e documento padronizado |
