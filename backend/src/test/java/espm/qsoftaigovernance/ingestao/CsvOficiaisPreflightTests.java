package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Evidência reproduzível do resultado contratual dos 17 arquivos entregues para homologação. */
class CsvOficiaisPreflightTests {

    private static final long LIMITE_BYTES = 5L * 1024 * 1024;
    private static final long LIMITE_REGISTROS = 10_000;
    private static final Map<String, ResultadoEsperado> REJEICOES = Map.of(
            "ai_usage_logs.csv", ResultadoEsperado.TAMANHO_EXCEDIDO,
            "builds.csv", ResultadoEsperado.QUANTIDADE_EXCEDIDA,
            "ai_billing.csv", ResultadoEsperado.ESQUEMA_INVALIDO,
            "ai_models.csv", ResultadoEsperado.ESQUEMA_INVALIDO,
            "ai_tools.csv", ResultadoEsperado.ESQUEMA_INVALIDO,
            "employees.csv", ResultadoEsperado.ESQUEMA_INVALIDO
    );

    @Test
    void classificaOsDezesseteArquivosOficiaisConformeOContratoV1() throws IOException {
        var diretorio = localizarDiretorio();
        Map<String, Path> arquivos;
        try (var caminhos = Files.list(diretorio)) {
            arquivos = caminhos.filter(path -> path.getFileName().toString().endsWith(".csv"))
                    .collect(Collectors.toMap(path -> path.getFileName().toString(), path -> path));
        }

        assertThat(arquivos).hasSize(17);
        assertThat(arquivos.keySet()).containsExactlyInAnyOrder(
                java.util.Arrays.stream(TipoArquivoCsv.values())
                        .map(TipoArquivoCsv::nomeArquivo).toArray(String[]::new));

        for (var tipo : TipoArquivoCsv.values()) {
            var caminho = arquivos.get(tipo.nomeArquivo());
            assertThat(TipoArquivoCsv.identificar(caminho.getFileName().toString()))
                    .as("tipo de %s", tipo.nomeArquivo()).contains(tipo);
            assertThat(classificar(caminho, tipo))
                    .as("resultado contratual de %s", tipo.nomeArquivo())
                    .isEqualTo(REJEICOES.getOrDefault(tipo.nomeArquivo(), ResultadoEsperado.COMPATIVEL));
        }
    }

    private static ResultadoEsperado classificar(Path caminho, TipoArquivoCsv tipo) throws IOException {
        if (Files.size(caminho) > LIMITE_BYTES) {
            return ResultadoEsperado.TAMANHO_EXCEDIDO;
        }
        try (BufferedReader leitor = Files.newBufferedReader(caminho, StandardCharsets.UTF_8)) {
            var cabecalho = leitor.readLine();
            var colunas = cabecalho == null ? Set.<String>of()
                    : java.util.Arrays.stream(cabecalho.split(",", -1)).collect(Collectors.toSet());
            if (!colunas.equals(tipo.colunas())) {
                return ResultadoEsperado.ESQUEMA_INVALIDO;
            }
            long registros = 0;
            while (leitor.readLine() != null) {
                registros++;
                if (registros > LIMITE_REGISTROS) {
                    return ResultadoEsperado.QUANTIDADE_EXCEDIDA;
                }
            }
        }
        return ResultadoEsperado.COMPATIVEL;
    }

    private static Path localizarDiretorio() {
        var relativo = Path.of("Sprints", "Sprint1", "SUI-141", "R_Exportado");
        for (var candidato : new Path[]{relativo, Path.of("..").resolve(relativo)}) {
            var absoluto = candidato.toAbsolutePath().normalize();
            if (Files.isDirectory(absoluto)) {
                return absoluto;
            }
        }
        throw new AssertionError("Diretório dos 17 CSVs oficiais não foi encontrado.");
    }

    private enum ResultadoEsperado {
        COMPATIVEL,
        TAMANHO_EXCEDIDO,
        QUANTIDADE_EXCEDIDA,
        ESQUEMA_INVALIDO
    }
}
