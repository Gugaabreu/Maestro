package br.edu.projetointegrado.integracao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Persiste os eventos gerados em um arquivo CSV. */
public class ExportadorCsv {

    public void exportar(Path arquivo, List<EventoSintetico> eventos) throws IOException {
        StringBuilder conteudo = new StringBuilder();
        conteudo.append("company_id,process_id,case_id,activity,sequence,timestamp,source\n");

        for (EventoSintetico evento : eventos) {
            conteudo.append(evento.companyId()).append(',')
                    .append(evento.processId()).append(',')
                    .append(evento.caseId()).append(',')
                    .append(evento.activity()).append(',')
                    .append(evento.sequence()).append(',')
                    .append(evento.timestamp().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append(',')
                    .append(evento.source()).append('\n');
        }

        Files.writeString(arquivo, conteudo, StandardCharsets.UTF_8);
    }
}
