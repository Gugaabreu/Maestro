package br.edu.projetointegrado.integracao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persiste metadados simples sobre a base que foi exportada. */
public class GeradorManifesto {

    public void gravar(Path arquivo, int quantidadeRegistros, long seed) throws IOException {
        String conteudo = "record_count=" + quantidadeRegistros + "\n"
                + "seed=" + seed + "\n"
                + "source=SYNTHETIC\n";
        Files.writeString(arquivo, conteudo, StandardCharsets.UTF_8);
    }
}
