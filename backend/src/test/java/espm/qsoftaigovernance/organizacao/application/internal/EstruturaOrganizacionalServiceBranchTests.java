package espm.qsoftaigovernance.organizacao.application.internal;

import espm.qsoftaigovernance.organizacao.application.DadosOrganizacionaisInvalidosException;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.CargoEntrada;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.ColaboradorAlteracao;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.ColaboradorEntrada;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.DepartamentoEntrada;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.EmpresaAlteracao;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.EmpresaEntrada;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.NomeAlteracao;
import espm.qsoftaigovernance.organizacao.application.spi.EstruturaOrganizacionalRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EstruturaOrganizacionalServiceBranchTests {

    private EstruturaOrganizacionalRepository repository;
    private EstruturaOrganizacionalService service;

    @BeforeEach
    void preparar() {
        repository = mock(EstruturaOrganizacionalRepository.class);
        service = new EstruturaOrganizacionalService(repository);
    }

    @Test
    void rejeitaObjetosDeEntradaAusentes() {
        assertThatThrownBy(() -> service.cadastrarEmpresa(null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarEmpresa("e1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarDepartamento("e1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarDepartamento("e1", "d1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarCargo("e1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarCargo("e1", "c1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarColaborador("e1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarColaborador("e1", "u1", null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejeitaIdentificadoresAusentesEmBrancoOuLongos(String id) {
        assertThatThrownBy(() -> service.consultarEmpresa(id)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.consultarDepartamento("e1", id)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.consultarCargo("e1", id)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.consultarColaborador("e1", id)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @Test
    void normalizaCamposDaEmpresaEPermiteQuantidadeZero() {
        service.cadastrarEmpresa(new EmpresaEntrada(" e1 ", " Empresa ", " Tecnologia ", " M ", 0));
        verify(repository).criarEmpresa("e1", "Empresa", "Tecnologia", "M", 0);

        service.atualizarEmpresa("e1", new EmpresaAlteracao("Empresa 2", "Serviços", "G", 20));
        verify(repository).atualizarEmpresa("e1", "Empresa 2", "Serviços", "G", 20);
    }

    @Test
    void rejeitaCamposObrigatoriosEQuantidadeInvalidaDaEmpresa() {
        assertThatThrownBy(() -> service.cadastrarEmpresa(new EmpresaEntrada("e1", null, "s", "p", 1)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarEmpresa(new EmpresaEntrada("e1", "n", " ", "p", 1)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarEmpresa(new EmpresaEntrada("e1", "n", "s", "x".repeat(51), 1)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarEmpresa(new EmpresaEntrada("e1", "n", "s", "p", null)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarEmpresa(new EmpresaEntrada("e1", "n", "s", "p", -1)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejeitaNomeOrganizacionalAusenteOuLongo(String nome) {
        assertThatThrownBy(() -> service.cadastrarDepartamento("e1", new DepartamentoEntrada("d1", nome)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarCargo("e1", new CargoEntrada("c1", nome)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @Test
    void normalizaNomesOrganizacionais() {
        service.cadastrarDepartamento("e1", new DepartamentoEntrada("d1", "  Engenharia  "));
        service.atualizarCargo("e1", "c1", new NomeAlteracao("  Desenvolvimento  "));
        verify(repository).criarDepartamento("e1", "d1", "Engenharia");
        verify(repository).atualizarCargo("e1", "c1", "Desenvolvimento");
    }

    @Test
    void colaboradorNormalizaCamposOpcionais() {
        var data = LocalDate.of(2025, 1, 1);
        service.cadastrarColaborador("e1", new ColaboradorEntrada(
                "u1", "d1", "c1", " Pleno ", data, " ", true
        ));
        service.atualizarColaborador("e1", "u1", new ColaboradorAlteracao(
                "d1", "c1", " Senior ", data, " CC-1 ", false
        ));
        verify(repository).criarColaborador("e1", "u1", "d1", "c1", "Pleno", data, null, true);
        verify(repository).atualizarColaborador("e1", "u1", "d1", "c1", "Senior", data, "CC-1", false);

        service.cadastrarColaborador("e1", new ColaboradorEntrada(
                "u2", "d1", "c1", "Junior", data, null, true
        ));
        verify(repository).criarColaborador("e1", "u2", "d1", "c1", "Junior", data, null, true);
    }

    @Test
    void colaboradorRejeitaDataSenioridadeECentroDeCustoInvalidos() {
        var data = LocalDate.of(2025, 1, 1);
        assertThatThrownBy(() -> service.cadastrarColaborador("e1", new ColaboradorEntrada(
                "u1", "d1", "c1", null, data, null, true
        ))).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarColaborador("e1", new ColaboradorEntrada(
                "u1", "d1", "c1", "Pleno", null, null, true
        ))).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrarColaborador("e1", new ColaboradorEntrada(
                "u1", "d1", "c1", "Pleno", data, "x".repeat(101), true
        ))).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @Test
    void consultasValidasDelegamAoRepositorio() {
        assertThatCode(() -> service.consultarEmpresa("e1")).doesNotThrowAnyException();
        assertThatCode(() -> service.consultarDepartamento("e1", "d1")).doesNotThrowAnyException();
        assertThatCode(() -> service.consultarCargo("e1", "c1")).doesNotThrowAnyException();
        assertThatCode(() -> service.consultarColaborador("e1", "u1")).doesNotThrowAnyException();
    }
}
