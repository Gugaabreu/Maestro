package espm.qsoftaigovernance.dashboards.application.spi;

import java.util.List;
import java.util.Optional;

public interface BaseProcessosSinteticos {
    boolean empresaDeDemonstracao(String empresa);

    Optional<Processo> consultar(String empresa, String processo);

    Metadados metadados();

    record Metadados(String versao, String fonte, String sha256Eventos, int minimoCasos) { }

    record Processo(String empresa, String id, String nome, List<Caso> casos) { }

    record Caso(String id, String particao, List<Evento> eventos) { }

    record Evento(int ordem, String atividade, String papel, Long duracaoSegundos) { }

    record Pacote(String versao, String fonte, String sha256Eventos, int minimoCasos, List<Processo> processos) { }
}
