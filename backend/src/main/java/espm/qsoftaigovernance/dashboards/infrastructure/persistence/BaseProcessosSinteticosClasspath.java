package espm.qsoftaigovernance.dashboards.infrastructure.persistence;

import espm.qsoftaigovernance.dashboards.application.spi.BaseProcessosSinteticos;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
@Profile("homologacao")
public class BaseProcessosSinteticosClasspath implements BaseProcessosSinteticos {
    private final JdbcClient jdbc;
    private final Pacote pacote;
    private final Map<Chave, Processo> processos;

    public BaseProcessosSinteticosClasspath(JdbcClient jdbc, JsonMapper json) throws IOException {
        this.jdbc = jdbc;
        var recurso = new ClassPathResource("processos/sui378-v1.1.0.json.gz");
        try (var entrada = new GZIPInputStream(recurso.getInputStream())) {
            pacote = json.readValue(entrada, Pacote.class);
        }
        processos = pacote.processos().stream().collect(Collectors.toUnmodifiableMap(
                item -> new Chave(item.empresa(), item.id()), Function.identity()));
    }

    @Override
    public boolean empresaDeDemonstracao(String empresa) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = :empresa)")
                .param("empresa", empresa).query(Boolean.class).single();
    }

    @Override
    public Optional<Processo> consultar(String empresa, String processo) {
        return Optional.ofNullable(processos.get(new Chave(empresa, processo)));
    }

    @Override
    public Metadados metadados() {
        return new Metadados(pacote.versao(), pacote.fonte(), pacote.sha256Eventos(), pacote.minimoCasos());
    }

    private record Chave(String empresa, String processo) { }
}
