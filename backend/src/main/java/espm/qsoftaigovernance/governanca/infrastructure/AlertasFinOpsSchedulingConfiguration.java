package espm.qsoftaigovernance.governanca.infrastructure;

import espm.qsoftaigovernance.governanca.application.AvaliarAlertasFinOpsUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "finops.alertas.agendamento-habilitado", havingValue = "true", matchIfMissing = true)
public class AlertasFinOpsSchedulingConfiguration {
    private final AvaliarAlertasFinOpsUseCase avaliador;

    public AlertasFinOpsSchedulingConfiguration(AvaliarAlertasFinOpsUseCase avaliador) {
        this.avaliador = avaliador;
    }

    @Scheduled(cron = "${finops.alertas.cron:0 10 0 * * *}", zone = "${finops.alertas.fuso:UTC}")
    void avaliarDiariamente() {
        avaliador.avaliarTodasAsEmpresas();
    }
}
