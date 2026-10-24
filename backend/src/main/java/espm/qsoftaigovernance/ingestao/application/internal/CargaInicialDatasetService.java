package espm.qsoftaigovernance.ingestao.application.internal;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase;
import espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/** Orquestra a carga em ordem referencial sem reutilizar o upload HTTP incremental. */
@Service
public class CargaInicialDatasetService implements CargaInicialDatasetUseCase {

    private static final String EMPRESA_DEMONSTRACAO = "C01";
    private static final List<Definicao> ORDEM = List.of(
            new Definicao("companies.csv", "COMPANIES"),
            new Definicao("departments.csv", "DEPARTMENTS"),
            new Definicao("employees.csv", "EMPLOYEES"),
            new Definicao("projects.csv", "PROJECTS"),
            new Definicao("ai_tools.csv", "AI_TOOLS"),
            new Definicao("ai_models.csv", "AI_MODELS"),
            new Definicao("approved_ai_tools.csv", "APPROVED_AI_TOOLS"),
            new Definicao("ai_licenses.csv", "AI_LICENSES"),
            new Definicao("ai_budgets.csv", "AI_BUDGETS"),
            new Definicao("ai_billing.csv", "AI_BILLING"),
            new Definicao("training_records.csv", "TRAINING_RECORDS"),
            new Definicao("ai_usage_logs.csv", "AI_USAGE_LOGS"),
            new Definicao("security_events.csv", "SECURITY_EVENTS"),
            new Definicao("issues.csv", "ISSUES"),
            new Definicao("pull_requests.csv", "PULL_REQUESTS"),
            new Definicao("builds.csv", "BUILDS"),
            new Definicao("deployments.csv", "DEPLOYMENTS")
    );

    private final CargaInicialDatasetPort port;
    private final Clock clock;

    public CargaInicialDatasetService(CargaInicialDatasetPort port, Clock clock) {
        this.port = port;
        this.clock = clock;
    }

    @Override
    public Resultado executar(Comando comando) {
        validar(comando);
        var arquivos = localizarArquivos(comando.diretorio());
        var atorId = resolverAtorGlobal(comando.atorId());
        var hashes = arquivos.stream().map(item -> sha256(item.caminho())).toList();
        var manifesto = sha256Manifesto(arquivos, hashes);
        var execucaoId = UUID.randomUUID();
        var inicio = clock.instant();
        port.iniciar(execucaoId, comando.empresaId(), atorId, comando.diretorio(), manifesto, inicio);
        var resultados = new ArrayList<Arquivo>();
        String arquivoAtual = null;
        ArquivoLocal itemAtual = null;
        String hashAtual = null;
        try {
            var escopo = port.prepararEscopo(comando.diretorio(), comando.empresaId());
            for (var indice = 0; indice < arquivos.size(); indice++) {
                var item = arquivos.get(indice);
                itemAtual = item;
                arquivoAtual = item.definicao().nome();
                var hash = hashes.get(indice);
                hashAtual = hash;
                if (port.arquivoJaCarregado(comando.empresaId(), item.definicao().tipo(), hash)) {
                    resultados.add(port.registrarDuplicado(execucaoId, item.caminho(), item.definicao().tipo(), hash));
                    continue;
                }
                resultados.add(port.carregar(execucaoId, item.caminho(), item.definicao().tipo(), hash,
                        comando.empresaId(), escopo));
            }
            port.provisionarPessoasSinteticas(comando.empresaId());
            var fim = clock.instant();
            port.concluir(execucaoId, fim);
            return new Resultado(execucaoId, comando.empresaId(), atorId, manifesto,
                    "SUCCESS", inicio, fim, List.copyOf(resultados), null);
        } catch (RuntimeException exception) {
            var fim = clock.instant();
            if (itemAtual != null && hashAtual != null) {
                var falha = exception instanceof CargaInicialDatasetPort.FalhaArquivoAuditavel auditavel
                        ? auditavel.resultado()
                        : new Arquivo(itemAtual.caminho().getFileName().toString(), itemAtual.definicao().tipo(),
                        hashAtual, "FAILED", 0, 0, 0, 0, 0, 0, 0, mensagemSegura(exception));
                port.registrarFalha(execucaoId, falha);
            }
            port.falhar(execucaoId, arquivoAtual, mensagemSegura(exception), fim);
            return new Resultado(execucaoId, comando.empresaId(), atorId, manifesto,
                    "FAILED", inicio, fim, List.copyOf(resultados), mensagemSegura(exception));
        }
    }

    private static void validar(Comando comando) {
        if (comando == null || comando.diretorio() == null || !Files.isDirectory(comando.diretorio())) {
            throw new IllegalArgumentException("O diretório dos 17 CSVs é obrigatório.");
        }
        if (!FormatoIdentificador.valido(comando.empresaId(), 64)) {
            throw new IllegalArgumentException("A carga sintética inicial está restrita à empresa C01.");
        }
        if (comando.atorId() == null || comando.atorId().isBlank() || comando.atorId().length() > 320) {
            throw new IllegalArgumentException("O identificador do PLATFORM_ADMIN é inválido.");
        }
    }

    private String resolverAtorGlobal(String referencia) {
        if (referencia.contains("@")) return port.localizarAtorGlobalPorEmail(referencia);
        if (!FormatoIdentificador.valido(referencia, 64)) {
            throw new IllegalArgumentException("O identificador do PLATFORM_ADMIN é inválido.");
        }
        port.validarAtorGlobal(referencia);
        return referencia;
    }

    private static List<ArquivoLocal> localizarArquivos(Path diretorio) {
        var raiz = diretorio.toAbsolutePath().normalize();
        return ORDEM.stream().map(definicao -> {
            var caminho = raiz.resolve(definicao.nome()).normalize();
            if (!Files.isRegularFile(caminho)) {
                throw new IllegalArgumentException("Arquivo obrigatório ausente: " + definicao.nome());
            }
            return new ArquivoLocal(definicao, caminho);
        }).toList();
    }

    private static String sha256(Path arquivo) {
        try (InputStream entrada = Files.newInputStream(arquivo)) {
            var digest = MessageDigest.getInstance("SHA-256");
            var buffer = new byte[64 * 1024];
            int lidos;
            while ((lidos = entrada.read(buffer)) >= 0) digest.update(buffer, 0, lidos);
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Não foi possível calcular o checksum de " + arquivo.getFileName(), exception);
        }
    }

    private static String sha256Manifesto(List<ArquivoLocal> arquivos, List<String> hashes) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (var indice = 0; indice < arquivos.size(); indice++) {
                digest.update((arquivos.get(indice).definicao().nome() + ':' + hashes.get(indice) + '\n')
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível", exception);
        }
    }

    private static String mensagemSegura(Throwable exception) {
        var mensagem = exception.getMessage();
        return mensagem == null ? "Falha não detalhada na carga inicial." : mensagem.substring(0, Math.min(500, mensagem.length()));
    }

    private record Definicao(String nome, String tipo) {
    }

    private record ArquivoLocal(Definicao definicao, Path caminho) {
    }
}
