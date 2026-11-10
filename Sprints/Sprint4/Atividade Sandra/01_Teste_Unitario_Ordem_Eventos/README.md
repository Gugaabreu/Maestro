# Projeto 1 — Teste unitário: ordem cronológica dos eventos

## Objetivo
Demonstrar um teste unitário para uma regra isolada: a sequência dos eventos de um mesmo caso deve respeitar a ordem temporal. O teste não acessa banco de dados, API ou arquivos externos.

## Tecnologia e abertura
- Java 21 ou superior.
- Maven.
- JUnit Jupiter 5.14.4.
- Projeto independente; não depende do projeto principal.

No IntelliJ IDEA:
1. Extraia o ZIP.
2. Use **File > Open** e selecione a pasta que contém `pom.xml`.
3. Aguarde o IntelliJ importar o projeto Maven e baixar as dependências.
4. Em **File > Project Structure > Project**, selecione um JDK 21 ou superior.
5. Abra `src/test/java/br/edu/projetointegrado/unitario`.

## Arquivos principais

| Arquivo | Responsabilidade |
|---|---|
| `EventoProcesso.java` | Representa uma atividade com empresa, processo, caso, sequência e horário. |
| `ImplementacaoRed.java` | Versão propositalmente incompleta: verifica a sequência numérica, mas ignora o horário. |
| `ImplementacaoGreen.java` | Versão corrigida: verifica também se o horário não retrocede. |
| `ExemploTestRedTest.java` | Executa os dois cenários contra a implementação RED. |
| `ExemploTestGreenTest.java` | Executa os mesmos cenários contra a implementação GREEN. |

## Cenários

**Cenário 1 — sequência válida**

| Atividade | Sequência | Horário |
|---|---:|---|
| Receber solicitação | 1 | 09:00 |
| Analisar solicitação | 2 | 09:15 |
| Finalizar solicitação | 3 | 09:30 |

Resultado esperado: aceitar.

**Cenário 2 — inversão temporal**

| Atividade | Sequência | Horário |
|---|---:|---|
| Receber solicitação | 1 | 09:00 |
| Analisar solicitação | 2 | 09:15 |
| Finalizar solicitação | 3 | 09:10 |

Resultado esperado: rejeitar, porque a terceira atividade aparece depois na sequência, mas tem horário anterior ao da segunda.

## Como executar no IntelliJ

Execute cada classe separadamente, usando a seta verde ao lado do nome da classe:

1. `ExemploTestRedTest` — a falha é intencional e comprova o defeito da implementação RED.
2. `ExemploTestGreenTest` — os seis resultados devem passar.

Cada método usa `@RepeatedTest(3)`. Assim, cada cenário aparece três vezes no painel de testes. Não é necessário comentar, descomentar ou editar código entre as execuções.

Também é possível executar apenas um cenário clicando na seta verde ao lado do método correspondente.

### Execução pelo Maven (opcional)
Na pasta do projeto, com Maven instalado e dependências disponíveis:

```bash
mvn -Dtest=ExemploTestRedTest test
mvn -Dtest=ExemploTestGreenTest test
```

O primeiro comando termina com falha de teste de propósito. O segundo deve terminar com BUILD SUCCESS.

**Importante:** não execute todas as classes de uma só vez para a demonstração, pois a classe RED contém falhas intencionais. Rode RED e GREEN separadamente.

## Resultado esperado

| Versão | Cenário válido (3 repetições) | Cenário inválido (3 repetições) | Resultado geral |
|---|---|---|---|
| RED | 3 aprovadas | 3 falhas esperadas | Falha intencional |
| GREEN | 3 aprovadas | 3 aprovadas | Todas aprovadas |

A repetição é feita para demonstrar que o comportamento se mantém nas três execuções; não é um teste de carga.

## Como explicar no vídeo

1. Apresente a regra: a sequência numérica e a ordem temporal precisam ser compatíveis.
2. Mostre a `ImplementacaoRed`: ela compara apenas os números de sequência e não olha os horários.
3. Abra `ExemploTestRedTest` e execute. O cenário válido passa; o cenário com inversão temporal falha três vezes, porque RED devolve `true` para dados que deveriam ser rejeitados.
4. Mostre a `ImplementacaoGreen`: além da sequência, ela compara os horários e rejeita uma regressão temporal.
5. Execute `ExemploTestGreenTest`. Os dois cenários passam três vezes.
6. Conclua: o mesmo teste identifica o defeito antes da correção e confirma o comportamento depois da correção.

## Estimativa e registro do tempo

Estimativa inicial de esforço, conforme o planejamento: **20 a 30 minutos** para preparar, executar RED e GREEN, analisar e registrar evidências. Isso é uma estimativa, não um tempo medido.

Registre o tempo real total depois de executar (incluindo preparação e análise). Registre também as durações individuais que o IntelliJ mostrar para cada repetição.

Consulte e preencha `REGISTRO_DE_EXECUCAO.md`.

## Observação sobre a demonstração TDD

As versões RED e GREEN estão em classes separadas para que sejam executadas individualmente sem alterar o código. É uma representação didática lado a lado das etapas do ciclo TDD: RED evidencia a regra ainda não atendida; GREEN mostra a implementação corrigida.
