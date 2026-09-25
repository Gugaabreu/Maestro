package espm.qsoftaigovernance.governanca.application.spi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public interface DadosAvaliacaoFinOpsRepository {
    List<String> listarEmpresas();
    List<Orcamento> listarOrcamentos(String empresaId, YearMonth periodo);
    List<Licenca> listarLicencasComVencimentoAte(String empresaId, LocalDate limite);
    List<String> listarProvedoresEsperados(String empresaId, YearMonth periodoAnterior);
    boolean possuiFatura(String empresaId, String provedor, YearMonth periodo);

    record Orcamento(long id, String centroCusto, BigDecimal limite, BigDecimal consumido) {}
    record Licenca(long id, String ferramentaId, String ferramentaNome, LocalDate expiracao) {}
}
