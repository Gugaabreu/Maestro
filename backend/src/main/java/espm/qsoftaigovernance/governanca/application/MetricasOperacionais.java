package espm.qsoftaigovernance.governanca.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/** Métricas agregadas e de baixa cardinalidade; nunca recebe conteúdo de usuário. */
@Component
public class MetricasOperacionais {

    public enum ResultadoOperacao {
        SUCCESS("success"), BLOCKED("blocked"), ERROR("error");

        private final String tag;

        ResultadoOperacao(String tag) { this.tag = tag; }
    }

    public enum CategoriaAlerta {
        LIMITE_TOKENS, LIMITE_CUSTO, MODELO_NAO_AUTORIZADO, RISCO_BLOQUEADO
    }

    private final MeterRegistry registry;
    private final AtomicInteger importacoesAtivas = new AtomicInteger();

    public MetricasOperacionais(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "O registro de métricas é obrigatório");
        Gauge.builder("qsoft.importacoes.ativas", importacoesAtivas, AtomicInteger::get)
                .description("Importações HTTP atualmente em processamento")
                .register(registry);
    }

    public void registrarGateway(ResultadoOperacao resultado, Long tokensEntrada, Long tokensSaida,
                                 BigDecimal custoUsd) {
        Counter.builder("qsoft.gateway.chamadas")
                .description("Chamadas processadas pelo Gateway de IA")
                .tag("resultado", resultado.tag)
                .register(registry)
                .increment();
        registrarResumo("qsoft.gateway.tokens.entrada", "Tokens de entrada processados", tokensEntrada);
        registrarResumo("qsoft.gateway.tokens.saida", "Tokens de saída processados", tokensSaida);
        if (custoUsd != null && custoUsd.signum() >= 0) {
            DistributionSummary.builder("qsoft.gateway.custo.usd")
                    .description("Custo agregado informado pelo provedor em USD")
                    .baseUnit("USD")
                    .register(registry)
                    .record(custoUsd.doubleValue());
        }
    }

    public void iniciarImportacao() {
        importacoesAtivas.incrementAndGet();
    }

    public void concluirImportacao(ResultadoOperacao resultado) {
        importacoesAtivas.updateAndGet(valor -> Math.max(0, valor - 1));
        Counter.builder("qsoft.importacoes.tentativas")
                .description("Tentativas de importação concluídas")
                .tag("resultado", resultado.tag)
                .register(registry)
                .increment();
    }

    public void registrarAlerta(CategoriaAlerta categoria) {
        Counter.builder("qsoft.alertas.gerados")
                .description("Alertas de governança gerados")
                .tag("categoria", categoria.name())
                .register(registry)
                .increment();
    }

    private void registrarResumo(String nome, String descricao, Long valor) {
        if (valor != null && valor >= 0) {
            DistributionSummary.builder(nome)
                    .description(descricao)
                    .baseUnit("tokens")
                    .register(registry)
                    .record(valor);
        }
    }
}
