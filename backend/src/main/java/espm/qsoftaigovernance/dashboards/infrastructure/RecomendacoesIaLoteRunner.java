package espm.qsoftaigovernance.dashboards.infrastructure;

import espm.qsoftaigovernance.dashboards.application.internal.PublicarRecomendacoesIaLote;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "maestro.recommendations.publish", havingValue = "true")
public class RecomendacoesIaLoteRunner implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(RecomendacoesIaLoteRunner.class);
    private final PublicarRecomendacoesIaLote lote;
    private final String periodo;

    public RecomendacoesIaLoteRunner(PublicarRecomendacoesIaLote lote,
                                    @Value("${maestro.recommendations.period}") String periodo) {
        this.lote = lote;
        this.periodo = periodo;
    }

    @Override
    public void run(ApplicationArguments args) {
        var quantidade = lote.publicar(LocalDate.parse(periodo));
        LOG.info("Publicação SUI-315 concluída para período {}. Snapshots inseridos: {}", periodo, quantidade);
    }
}
