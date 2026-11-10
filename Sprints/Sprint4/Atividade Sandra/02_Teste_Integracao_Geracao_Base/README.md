# Projeto 2 — Teste de integração: geração da base sintética

## Objetivo
Demonstrar se três componentes trabalham de forma compatível: o gerador de eventos sintéticos, o exportador CSV e o gerador do manifesto. A regra verificada é simples: a quantidade informada no manifesto precisa ser igual à quantidade de registros (linhas sem o cabeçalho) realmente gravada no CSV.

O teste usa arquivos reais em uma pasta temporária. Não depende de banco de dados, API, rede ou dados pessoais.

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
5. Abra `src/test/java/br/edu/projetointegrado/integracao`.

## Arquivos principais

| Arquivo | Responsabilidade |
|---|---|
| `EventoSintetico.java` | Representa um evento sintético exportável. |
| `GeradorEventosSinteticos.java` | Gera a lista de eventos a partir da quantidade e da seed. |
| `ExportadorCsv.java` | Grava os eventos em `eventos.csv`. |
| `GeradorManifesto.java` | Grava a contagem, a seed e a origem em `manifesto.properties`. |
| `ImplementacaoRed.java` | Orquestra os componentes, mas grava no manifesto uma contagem propositalmente menor que o CSV. |
| `ImplementacaoGreen.java` | Orquestra os mesmos componentes e grava a contagem real exportada. |
| `ExemploTestRedTest.java` | Executa os dois cenários contra a pipeline RED. |
| `ExemploTestGreenTest.java` | Executa os mesmos cenários contra a pipeline GREEN. |

## Cenários

**Cenário 1 — amostra padrão:** gerar 5 eventos. O CSV deve conter 5 linhas de dados e o manifesto deve declarar `record_count=5`.

**Cenário 2 — amostra reduzida:** gerar 2 eventos. O CSV deve conter 2 linhas de dados e o manifesto deve declarar `record_count=2`.

Cada repetição utiliza uma pasta temporária própria, evitando que arquivos de uma execução anterior afetem a próxima. A seed fixa é `42`, permitindo reproduzir os mesmos dados.

## Fluxo que o teste integra

1. `GeradorEventosSinteticos` cria a lista de eventos.
2. `ExportadorCsv` grava `eventos.csv`.
3. `GeradorManifesto` grava `manifesto.properties`.
4. O teste lê os dois arquivos e compara a contagem de registros.

Essa comparação é o ponto central da demonstração: as saídas de dois componentes diferentes precisam concordar.

## Como executar no IntelliJ

Execute cada classe separadamente, usando a seta verde ao lado do nome da classe:

1. `ExemploTestRedTest` — as falhas são intencionais: o CSV contém todos os registros, mas o manifesto declara um a menos.
2. `ExemploTestGreenTest` — os seis resultados devem passar porque o manifesto passa a registrar a contagem efetivamente exportada.

Cada método usa `@RepeatedTest(3)`. Assim, os dois cenários são executados três vezes na respectiva versão. Para executar apenas um cenário, clique na seta verde ao lado do método.

### Execução pelo Maven (opcional)
Na pasta do projeto, com Maven instalado e dependências disponíveis:

```bash
mvn -Dtest=ExemploTestRedTest test
mvn -Dtest=ExemploTestGreenTest test
```

O primeiro comando termina com falha de teste de propósito. O segundo deve terminar com BUILD SUCCESS.

**Importante:** não execute todas as classes de uma só vez para a demonstração, pois a classe RED contém falhas intencionais. Rode RED e GREEN separadamente.

## Resultado esperado

| Versão | Amostra padrão (3 repetições) | Amostra reduzida (3 repetições) | Resultado geral |
|---|---|---|---|
| RED | 3 falhas esperadas (manifesto informa 4, CSV tem 5) | 3 falhas esperadas (manifesto informa 1, CSV tem 2) | Falha intencional |
| GREEN | 3 aprovadas (5 = 5) | 3 aprovadas (2 = 2) | Todas aprovadas |

A repetição demonstra que a validação mantém o comportamento nos três ensaios. Não é teste de carga.

## Como explicar no vídeo

1. Explique que não basta gerar o CSV: o manifesto também precisa descrever corretamente o arquivo gerado.
2. Mostre o fluxo entre gerador, exportador CSV e manifesto.
3. Abra `ImplementacaoRed`: a exportação grava todos os eventos, mas a contagem registrada no manifesto é subtraída em uma unidade.
4. Execute `ExemploTestRedTest`. Os dois cenários falham três vezes, pois as contagens divergem.
5. Abra `ImplementacaoGreen`: a contagem do manifesto passa a vir de `eventos.size()`, isto é, do total efetivamente gerado e exportado.
6. Execute `ExemploTestGreenTest`. As duas amostras passam três vezes.
7. Conclua: o teste de integração verifica a compatibilidade entre os artefatos produzidos pelos componentes.

## Estimativa e registro do tempo

Estimativa inicial de esforço, conforme o planejamento: **30 a 45 minutos** para preparar, executar RED e GREEN, analisar e registrar evidências. Isso é uma estimativa, não um tempo medido.

Registre o tempo real total depois de executar (incluindo preparação e análise). Registre também as durações individuais que o IntelliJ mostrar para cada repetição.

Consulte e preencha `REGISTRO_DE_EXECUCAO.md`.

## Observação sobre a demonstração TDD

As versões RED e GREEN estão em classes separadas para que sejam executadas individualmente sem alterar o código. É uma representação didática lado a lado das etapas do ciclo TDD: RED evidencia uma inconsistência; GREEN mostra a correção.
