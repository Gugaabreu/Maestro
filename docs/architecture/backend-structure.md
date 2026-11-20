# Estrutura Inicial do Monólito Modular

> **Versão:** 1.0<br>
> **Status:** Implementado — aguardando revisão da equipe<br>
> **Arquitetura de referência:** [ADR-001](adr/ADR-001-monolito-modular.md) e [Módulos do backend](c4/03-modulos-backend.md)

## Objetivo

Materializar no código os limites definidos para o monólito modular e estabelecer uma organização sustentável para as funcionalidades do MVP. A estrutura prioriza módulos de negócio, e cada módulo contém suas próprias camadas técnicas.

## Estrutura de pacotes

```text
espm.qsoftaigovernance
├── identidade
├── organizacao
├── ingestao
├── gatewayia
├── governanca
├── metricas
├── creditos
├── dashboards
└── aprendizado
```

Cada módulo possui a mesma estrutura interna:

```text
<modulo>
├── interfaces       # adaptadores de entrada
├── application      # casos de uso e API pública
├── domain           # estado e regras de negócio
└── infrastructure   # persistência e integrações técnicas
```

Os pacotes de primeiro nível são declarados como módulos pelo `@ApplicationModule`. O pacote `application` é a única interface nomeada como `api` pelo Spring Modulith. Classes das demais camadas são detalhes internos e não devem ser importadas por outro módulo.

## Módulos e dependências permitidas

| Pacote | Responsabilidade | Pode depender de |
| --- | --- | --- |
| `identidade` | Autenticação, autorização, usuários e perfis. | Nenhum módulo. |
| `organizacao` | Empresas, áreas, equipes, colaboradores e isolamento organizacional. | Nenhum módulo. |
| `ingestao` | Lotes, validação, idempotência, rejeições e rastreabilidade. | `organizacao::api` |
| `gatewayia` | Provedores de IA, risco e metadados permitidos. | `identidade::api`, `organizacao::api`, `governanca::api` |
| `governanca` | Consumo, FinOps, orçamento, risco e auditoria. | Nenhum módulo. |
| `metricas` | KPIs, ROI, AI Literacy e AI Maturity Score. | `organizacao::api`, `identidade::api` |
| `creditos` | Pontos, níveis, missões e reconhecimento não punitivo. | `metricas::api` |
| `dashboards` | Consultas por perfil, projeções e relatórios. | `metricas::api`, `governanca::api`, `creditos::api`, `identidade::api` |
| `aprendizado` | Catálogo, oferta, progresso e avaliação de microlearning. | `metricas::api`, `governanca::api`, `gatewayia::api`, `organizacao::api`, `identidade::api` |

As dependências refletem o diagrama C4 vigente. Qualquer nova dependência deve ser justificada, adicionada explicitamente ao módulo e validada no build.

## Responsabilidade das camadas

| Camada | Responsabilidade | Dependências permitidas |
| --- | --- | --- |
| `interfaces` | Receber entradas, validar formato e adaptar respostas. | `application` |
| `application` | Definir casos de uso, portas e coordenação do fluxo. | `domain` |
| `domain` | Encapsular entidades, objetos de valor e invariantes. | Nenhuma camada interna. |
| `infrastructure` | Implementar portas de persistência e integrações. | `application` e `domain` |

Fluxo adotado:

```text
Interfaces → Application → Domain ← Infrastructure
```

## Exemplo estrutural mínimo

O módulo `organizacao` contém um fluxo de consulta sem endpoint HTTP e sem persistência definitiva:

- `Organizacao` e `OrganizacaoId` encapsulam estado e invariantes do domínio;
- `ConsultarOrganizacaoUseCase` define a porta de entrada pública;
- `OrganizacaoRepository` define a abstração de saída;
- `ConsultarOrganizacaoService` depende da abstração, não do adaptador;
- `OrganizacaoRepositoryEmMemoria` implementa a porta para validar a inversão de dependência;
- `OrganizacaoQueryHandler` demonstra a dependência de `interfaces` para `application`.

O adaptador em memória não é um componente Spring e não substitui a futura persistência PostgreSQL. Ele existe apenas para tornar compilável e testável a estrutura inicial.

## OOP e SOLID aplicados

- **Encapsulamento:** os campos de `Organizacao` são privados e suas invariantes são verificadas na construção.
- **Abstração:** casos de uso e persistência são representados por interfaces pequenas e específicas.
- **Responsabilidade única:** entidade, caso de uso, porta, adaptador e entrada possuem motivos distintos para mudança.
- **Segregação de interfaces:** a consulta expõe somente a operação necessária.
- **Inversão de dependência:** o serviço de aplicação conhece `OrganizacaoRepository`, não sua implementação.
- **Aberto para extensão:** um adaptador PostgreSQL poderá substituir o adaptador em memória sem alterar o caso de uso.

## Validação automática

O build executa:

- `ApplicationModules.verify()` para encapsulamento, dependências declaradas e ciclos entre módulos;
- ArchUnit para impedir ciclos entre os pacotes de negócio;
- ArchUnit para validar o fluxo entre as quatro camadas;
- ArchUnit para impedir classes de negócio fora das quatro camadas definidas;
- ArchUnit para impedir que o domínio dependa de aplicação, interfaces, infraestrutura, Spring ou Jakarta;
- teste da matriz de dependências permitidas entre os oito módulos;
- testes unitários do exemplo de Organização.

## Regras para evolução

1. Criar funcionalidades dentro do módulo responsável, nunca em camadas técnicas globais.
2. Expor para outros módulos apenas contratos do named interface `api`.
3. Não acessar entidades ou repositórios de outro módulo.
4. Definir portas na aplicação e implementá-las na infraestrutura.
5. Não adicionar dependência modular sem atualizar a documentação e os testes.
6. Manter entidades de domínio independentes de Spring, persistência e transporte.

## Revisão

A estrutura está implementada e validada tecnicamente. A aprovação formal da equipe deverá ser registrada no Pull Request antes do merge para concluir integralmente a Definition of Done.
