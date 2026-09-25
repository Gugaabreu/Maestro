package espm.qsoftaigovernance.ingestao;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Executa o ciclo HTTP, a idempotência e o isolamento das importações no PostgreSQL real do CI. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "server.tomcat.max-swallow-size=8MB"
})
@ActiveProfiles(value = "postgresql-schema", inheritProfiles = false)
class ImportacaoPostgreSqlIT extends ImportacaoEndpointTests {
}
