# ADR-002 — Spring Boot como tecnologia principal do backend

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 26/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Rodrigo Neiland e Equipe Ananditos |
| Escopo | Container API de Negócio |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

A plataforma precisa disponibilizar APIs para cadastro de empresas e usuários, autenticação, autorização, consultas de indicadores, AI Credits, importação de dados e integração com provedores de Inteligência Artificial.

Também é necessário aplicar regras de negócio, controlar transações, validar dados, acessar um banco relacional e implementar testes automatizados.

A equipe já possui experiência acadêmica com Java e Spring Boot, reduzindo o risco de aprendizado durante o desenvolvimento.

## Direcionadores da decisão

* Experiência da equipe com Java e o ecossistema Spring.
* Necessidade de API REST, segurança, validação, persistência e transações.
* Compatibilidade com o monólito modular e testes arquiteturais.
* Ecossistema maduro, documentação ampla e suporte a aplicações corporativas.
* Versão estável já fixada no `pom.xml` do projeto.

## Decisão

O backend será implementado utilizando:

* Java 25 LTS;
* Spring Boot 4.1.1;
* Spring Modulith 2.1.1;
* Spring Web;
* Spring Data JPA;
* Spring Security;
* Bean Validation;
* Maven para gerenciamento do projeto;
* JUnit e Mockito para testes.

O conjunto Spring Boot e Spring Modulith será responsável por:

* disponibilizar a API REST;
* executar as regras de negócio;
* autenticar e autorizar usuários;
* controlar transações;
* persistir dados;
* integrar-se ao provedor de IA;
* fornecer dados para o frontend;
* registrar eventos relevantes de auditoria;
* reconhecer os módulos de negócio e verificar suas fronteiras com Spring Modulith.

As regras de negócio não deverão permanecer nos controllers. Os controllers serão responsáveis por receber requisições, validar o formato de entrada e devolver respostas HTTP. Cada módulo de negócio terá camadas internas de apresentação, aplicação, domínio e infraestrutura.

## Alternativas consideradas

### Node.js com NestJS

Possui boa estrutura para APIs, mas exigiria uma mudança de stack e maior esforço de aprendizado para parte da equipe.

### Python com FastAPI ou Django

Facilitaria a integração com Analytics, mas misturaria as responsabilidades transacionais do sistema com o processamento analítico.

### Java sem Spring Boot

Ofereceria maior controle, mas aumentaria significativamente o volume de configuração e infraestrutura implementada manualmente.

## Justificativa técnica e de negócio

Java 25, Spring Boot 4.1.1 e Spring Modulith 2.1.1 atendem às necessidades transacionais, de segurança e de modularidade da plataforma com componentes integrados. A escolha reduz código de infraestrutura, facilita testes e mantém alinhamento com o conhecimento disponível na equipe.

Para o negócio, a stack reduz o risco de atraso no MVP e oferece base consolidada para autenticação, auditoria, integração com IA e evolução dos módulos.

## Consequências

### Positivas

* aproveitamento do conhecimento da equipe;
* ecossistema maduro para aplicações corporativas;
* integração com JPA, segurança e validação;
* suporte a testes automatizados;
* facilidade de documentação da API;
* compatibilidade com a arquitetura modular escolhida;
* fronteiras modulares verificáveis durante o build.

### Negativas e trade-offs

* maior consumo de memória que alternativas mais leves;
* necessidade de compreender corretamente o ecossistema Spring;
* risco de dependência excessiva do framework;
* necessidade de manter alinhadas as versões do Spring Boot e do Spring Modulith;
* configurações incorretas podem gerar problemas difíceis de diagnosticar;
* atualizações futuras do Spring podem exigir alterações.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Incompatibilidade entre dependências do ecossistema Spring | Alto | Utilizar BOMs compatíveis, builds reproduzíveis e testes após atualizações. |
| Regras de negócio migrarem para controllers ou framework | Médio | Aplicar camadas por módulo e revisar responsabilidades. |
| Consumo de memória superior ao necessário | Médio | Medir a aplicação, ajustar JVM e evitar dependências não utilizadas. |
| Atualizações introduzirem quebra de compatibilidade | Médio | Fixar versões e atualizar por Pull Requests dedicados. |
| Configuração incorreta de segurança | Alto | Testes de autorização, revisão do Spring Security e negação por padrão. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | Implementa internamente o sistema de interesse. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Define Java 25, Spring Boot 4.1.1 e Spring Modulith 2.1.1 para o container API de Negócio. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Fornece a base técnica do monólito modular e das camadas internas de cada módulo. |

## Critérios de conformidade

* Controllers não deverão conter regras de negócio.
* Dependências deverão ser injetadas pelo Spring.
* Entradas da API deverão ser representadas por DTOs.
* Entidades JPA não deverão ser expostas diretamente nas respostas.
* O modelo modular deverá ser verificado automaticamente pelo Spring Modulith.
* Versões do Java, Spring Boot e Spring Modulith deverão ser padronizadas no `pom.xml`, Docker e documentação.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 26/08/2026 | 0.1 | Rodrigo Neiland | Não registrado | Registro inicial |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Atualizado para Spring Boot 4.1.1 e padronizado |
| 31/08/2026 | 1.1 | Equipe Ananditos | A definir | Adicionado Spring Modulith 2.1.1 e alinhamento com as camadas internas |
