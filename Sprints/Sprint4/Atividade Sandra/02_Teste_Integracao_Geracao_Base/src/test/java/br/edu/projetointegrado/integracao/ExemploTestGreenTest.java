package br.edu.projetointegrado.integracao;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Integra gerador, exportador CSV e manifesto; cada cenário é repetido três vezes. */
public class ExemploTestGreenTest {

    private final ImplementacaoGreen implementacao = new ImplementacaoGreen();
    private static final long SEED_FIXA = 42L;

    @RepeatedTest(value = 3, name = "Amostra padrão (5 registros) - repetição {currentRepetition}/{totalRepetitions}")
    void deveManterContagemDaAmostraPadrao(@TempDir Path diretorioTemporario) throws IOException {
        // Arrange: configuração com cinco registros e uma pasta exclusiva para esta repetição.
        Path saida = diretorioTemporario.resolve("amostra-padrao");

        // Act: executa geração, exportação CSV e criação do manifesto.
        implementacao.gerarBase(saida, 5, SEED_FIXA);

        // Assert: compara a quantidade real do CSV com a quantidade declarada no manifesto.
        conferirContagens(saida, 5);
    }

    @RepeatedTest(value = 3, name = "Amostra reduzida (2 registros) - repetição {currentRepetition}/{totalRepetitions}")
    void deveManterContagemDaAmostraReduzida(@TempDir Path diretorioTemporario) throws IOException {
        // Arrange: configuração reduzida com dois registros e pasta exclusiva.
        Path saida = diretorioTemporario.resolve("amostra-reduzida");

        // Act: executa a mesma pipeline com uma quantidade menor de registros.
        implementacao.gerarBase(saida, 2, SEED_FIXA);

        // Assert: manifesto e CSV precisam informar dois registros.
        conferirContagens(saida, 2);
    }

    private void conferirContagens(Path diretorio, int quantidadeEsperada) throws IOException {
        Path arquivoCsv = diretorio.resolve("eventos.csv");
        Path arquivoManifesto = diretorio.resolve("manifesto.properties");

        List<String> linhasCsv = Files.readAllLines(arquivoCsv, StandardCharsets.UTF_8);
        long quantidadeNoCsv = linhasCsv.stream()
                .skip(1) // Ignora o cabeçalho.
                .filter(linha -> !linha.isBlank())
                .count();

        Properties propriedades = new Properties();
        try (Reader leitor = Files.newBufferedReader(arquivoManifesto, StandardCharsets.UTF_8)) {
            propriedades.load(leitor);
        }
        long quantidadeNoManifesto = Long.parseLong(propriedades.getProperty("record_count"));

        assertEquals(quantidadeEsperada, quantidadeNoCsv,
                "O CSV deveria conter a quantidade de registros solicitada.");
        assertEquals(quantidadeNoCsv, quantidadeNoManifesto,
                "O manifesto deve informar a mesma quantidade de registros gravada no CSV.");
    }

}
