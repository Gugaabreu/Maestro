package espm.qsoftaigovernance.ingestao.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Mantém vivas as tentativas cujo multipart ainda está sendo recebido. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class HistoricoAgendamentoConfiguration {
}
