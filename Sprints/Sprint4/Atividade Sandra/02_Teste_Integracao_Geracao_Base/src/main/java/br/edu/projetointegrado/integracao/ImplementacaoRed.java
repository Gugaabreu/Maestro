package br.edu.projetointegrado.integracao;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** RED: o manifesto registra um valor menor que o total exportado (defeito proposital). */
public class ImplementacaoRed {

    private final GeradorEventosSinteticos gerador = new GeradorEventosSinteticos();
    private final ExportadorCsv exportador = new ExportadorCsv();
    private final GeradorManifesto manifesto = new GeradorManifesto();

    public void gerarBase(Path diretorioSaida, int quantidade, long seed) throws IOException {
        Files.createDirectories(diretorioSaida);

        // Etapa 1: gerar eventos sintéticos.
        List<EventoSintetico> eventos = gerador.gerar(quantidade, seed);

        // Etapa 2: exportar os eventos para CSV.
        exportador.exportar(diretorioSaida.resolve("eventos.csv"), eventos);

        // Etapa 3: registrar no manifesto a contagem da base exportada.
        // Defeito RED: subtrai um registro mesmo depois de exportar todos.
        int quantidadeNoManifesto = Math.max(0, eventos.size() - 1);
        manifesto.gravar(diretorioSaida.resolve("manifesto.properties"), quantidadeNoManifesto, seed);
    }
}
