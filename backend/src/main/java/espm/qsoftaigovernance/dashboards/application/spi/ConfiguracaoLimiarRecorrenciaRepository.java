package espm.qsoftaigovernance.dashboards.application.spi;

import espm.qsoftaigovernance.dashboards.application.ConfiguracaoLimiarRecorrencia;

import java.util.Optional;

public interface ConfiguracaoLimiarRecorrenciaRepository {
    Optional<ConfiguracaoLimiarRecorrencia> consultar(String empresaId);
    void salvar(String empresaId, String usuarioId, ConfiguracaoLimiarRecorrencia configuracao);
}
