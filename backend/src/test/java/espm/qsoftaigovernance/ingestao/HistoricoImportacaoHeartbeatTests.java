package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.ingestao.infrastructure.HistoricoImportacaoJdbcService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HistoricoImportacaoHeartbeatTests {

    @Test
    void retiradaDaTentativaEsperaHeartbeatEmAndamentoAntesDoBloqueioDeProcessamento() throws Exception {
        var atualizacaoIniciada = new CountDownLatch(1);
        var liberarAtualizacao = new CountDownLatch(1);
        var idsAtualizados = new CopyOnWriteArrayList<String>();
        var jdbc = new JdbcTemplate() {
            @Override
            public int update(String sql, Object... argumentos) {
                idsAtualizados.add((String) argumentos[1]);
                if (idsAtualizados.size() == 1) {
                    atualizacaoIniciada.countDown();
                    try {
                        if (!liberarAtualizacao.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("O teste não liberou o heartbeat.");
                        }
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(exception);
                    }
                }
                return 1;
            }
        };
        var historico = new HistoricoImportacaoJdbcService(jdbc, Clock.systemUTC());
        historico.acompanhar("TENTATIVA-A");
        historico.acompanhar("TENTATIVA-B");
        var executor = Executors.newFixedThreadPool(2);
        try {
            var heartbeat = executor.submit(historico::atualizarAtividade);
            assertThat(atualizacaoIniciada.await(5, TimeUnit.SECONDS)).isTrue();
            var emAtualizacao = idsAtualizados.getFirst();
            var retiradaIniciada = new CountDownLatch(1);
            var retirada = executor.submit(() -> {
                retiradaIniciada.countDown();
                historico.pararAcompanhamento(emAtualizacao);
            });
            assertThat(retiradaIniciada.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> retirada.get(200, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);

            liberarAtualizacao.countDown();
            heartbeat.get(5, TimeUnit.SECONDS);
            retirada.get(5, TimeUnit.SECONDS);
            assertThat(idsAtualizados).containsExactlyInAnyOrder("TENTATIVA-A", "TENTATIVA-B");

            idsAtualizados.clear();
            historico.atualizarAtividade();
            assertThat(idsAtualizados).containsExactly(
                    emAtualizacao.equals("TENTATIVA-A") ? "TENTATIVA-B" : "TENTATIVA-A");
        } finally {
            liberarAtualizacao.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void nomeAusenteNoMultipartNaoEhMarcadoComoVerificado() {
        var parametros = new AtomicReference<List<Object>>();
        var jdbc = new JdbcTemplate() {
            @Override
            public int update(String sql, Object... argumentos) {
                parametros.set(List.of(argumentos[0], argumentos[1]));
                return 1;
            }
        };
        var historico = new HistoricoImportacaoJdbcService(jdbc, Clock.systemUTC());

        historico.identificarArquivo("TENTATIVA-SEM-NOME", "  ");

        assertThat(parametros.get()).containsExactly("[sem-nome]", false);
    }
}
