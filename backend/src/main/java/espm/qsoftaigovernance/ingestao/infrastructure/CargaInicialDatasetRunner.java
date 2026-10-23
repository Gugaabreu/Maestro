package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Entrada CLI opt-in; não expõe endpoint de carga em massa. */
@Component
@ConditionalOnProperty(name = "maestro.initial-load.enabled", havingValue = "true")
public class CargaInicialDatasetRunner implements ApplicationRunner {

    private static final String CONFIRMACAO_ESPERADA = "CARREGAR_DADOS_SINTETICOS_C01";

    private final CargaInicialDatasetUseCase carga;
    private final JsonMapper json;
    private final Path diretorio;
    private final Path relatorio;
    private final String empresaId;
    private final String atorId;
    private final String confirmacao;

    public CargaInicialDatasetRunner(
            CargaInicialDatasetUseCase carga,
            JsonMapper json,
            @Value("${maestro.initial-load.directory:}") String diretorio,
            @Value("${maestro.initial-load.report:build/initial-load-report.json}") String relatorio,
            @Value("${maestro.initial-load.company-id:}") String empresaId,
            @Value("${maestro.initial-load.actor-id:}") String atorId,
            @Value("${maestro.initial-load.confirmation:}") String confirmacao
    ) {
        this.carga = carga;
        this.json = json;
        this.diretorio = diretorio.isBlank() ? null : Path.of(diretorio).toAbsolutePath().normalize();
        this.relatorio = Path.of(relatorio).toAbsolutePath().normalize();
        this.empresaId = empresaId;
        this.atorId = atorId;
        this.confirmacao = confirmacao;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!CONFIRMACAO_ESPERADA.equals(confirmacao)) {
            throw new IllegalStateException("Confirmação operacional da carga sintética ausente.");
        }
        if ("ALL".equalsIgnoreCase(empresaId)) {
            for (var indice = 1; indice <= 18; indice++) executarEmpresa("C%02d".formatted(indice));
            return;
        }
        var resultado = carga.executar(new CargaInicialDatasetUseCase.Comando(diretorio, empresaId, atorId));
        gravarRelatorio(resultado);
        if (!"SUCCESS".equals(resultado.status())) {
            throw new IllegalStateException("Carga inicial falhou; consulte o relatório sanitizado: " + relatorio);
        }
    }

    private void executarEmpresa(String empresa) {
        var resultado = carga.executar(new CargaInicialDatasetUseCase.Comando(diretorio, empresa, atorId));
        gravarRelatorio(resultado);
        if (!"SUCCESS".equals(resultado.status())) {
            throw new IllegalStateException("Carga inicial falhou para " + empresa + ".");
        }
    }

    private void gravarRelatorio(CargaInicialDatasetUseCase.Resultado resultado) {
        try {
            var pai = relatorio.getParent();
            if (pai != null) Files.createDirectories(pai);
            Files.writeString(relatorio, json.writerWithDefaultPrettyPrinter().writeValueAsString(resultado));
        } catch (IOException exception) {
            throw new IllegalStateException("Não foi possível gravar o relatório da carga inicial.", exception);
        }
    }
}
