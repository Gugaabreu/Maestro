package espm.qsoftaigovernance.ingestao.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvStreamingReaderTests {

    @TempDir
    Path diretorio;

    private final CsvStreamingReader leitor = new CsvStreamingReader();

    @Test
    void leBomVirgulaEAspasEscapadasSemPerderNumeroDaLinha() throws Exception {
        var arquivo = diretorio.resolve("dados.csv");
        Files.writeString(arquivo, "\uFEFFid,nome\n1,\"Equipe, IA\"\n2,\"Ana \"\"Nina\"\"\"\n",
                StandardCharsets.UTF_8);
        var registros = new ArrayList<CsvStreamingReader.Registro>();

        leitor.ler(arquivo, List.of("id", "nome"), registros::add);

        assertThat(registros).hasSize(2);
        assertThat(registros.getFirst().linha()).isEqualTo(2);
        assertThat(registros.getFirst().texto("nome")).isEqualTo("Equipe, IA");
        assertThat(registros.getLast().texto("nome")).isEqualTo("Ana \"Nina\"");
    }

    @Test
    void rejeitaCabecalhoColunasAspasEUtf8Invalidos() throws Exception {
        var arquivo = diretorio.resolve("dados.csv");
        Files.writeString(arquivo, "id,nome\n1,Ana\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> leitor.ler(arquivo, List.of("nome", "id"), registro -> { }))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("Cabeçalho");

        Files.writeString(arquivo, "id,nome\n1\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> leitor.ler(arquivo, List.of("id", "nome"), registro -> { }))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("colunas");

        Files.writeString(arquivo, "id,nome\n1,\"Ana\n", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> leitor.ler(arquivo, List.of("id", "nome"), registro -> { }))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("Aspas");

        Files.write(arquivo, new byte[]{'i', 'd', '\n', (byte) 0xC3, 0x28});
        assertThatThrownBy(() -> leitor.ler(arquivo, List.of("id"), registro -> { }))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("ler");
    }

    @Test
    void rejeitaCampoObrigatorioAusente() throws Exception {
        var arquivo = diretorio.resolve("dados.csv");
        Files.writeString(arquivo, "id,nome\n1, \n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> leitor.ler(arquivo, List.of("id", "nome"), registro -> registro.texto("nome")))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("obrigatório");

        var registro = new CsvStreamingReader.Registro(3, java.util.Map.of());
        assertThat(registro.opcional("ausente")).isNull();
        assertThatThrownBy(() -> registro.texto("ausente")).isInstanceOf(CargaInicialException.class);
    }
}
