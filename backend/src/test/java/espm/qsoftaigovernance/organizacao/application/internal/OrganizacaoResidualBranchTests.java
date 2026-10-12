package espm.qsoftaigovernance.organizacao.application.internal;

import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.SalvarDepartamento;
import espm.qsoftaigovernance.organizacao.application.DadosOrganizacionaisInvalidosException;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import espm.qsoftaigovernance.organizacao.application.spi.DepartamentoAdminRepository;
import espm.qsoftaigovernance.organizacao.application.spi.GerenciaOrganizacionalRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrganizacaoResidualBranchTests {

    @Test
    void gerenciaRejeitaCadaFormatoInvalidoDeIdentificador() {
        var repository = mock(GerenciaOrganizacionalRepository.class);
        var service = new GerenciaOrganizacionalService(repository);

        for (String id : new String[]{null, " ", "x".repeat(65), "id\0invalido"}) {
            assertThatThrownBy(() -> service.consultar(id, "gerente"))
                    .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        }
        verifyNoInteractions(repository);
    }

    @Test
    void gerenciaRejeitaCadaLimiteDePaginacaoEPermiteFiltroOpcional() {
        var repository = mock(GerenciaOrganizacionalRepository.class);
        var service = new GerenciaOrganizacionalService(repository);

        assertThatThrownBy(() -> service.listar("empresa", null, -1, 20)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.listar("empresa", null, 0, 0)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.listar("empresa", null, 0, 101)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.listar("empresa", null, Integer.MAX_VALUE, 100)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);

        service.listar("empresa", null, 0, 100);
        service.listar("empresa", "departamento", 0, 100);
        verify(repository).listar("empresa", null, 0, 100);
        verify(repository).listar("empresa", "departamento", 0, 100);
    }

    @Test
    void cadastroDeDepartamentoValidaComandoEmpresaCamposEGerente() {
        var repository = mock(DepartamentoAdminRepository.class);
        var service = new AdministrarDepartamentosService(repository);

        assertThatThrownBy(() -> service.cadastrar(null)).isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(new SalvarDepartamento("id", null, "Nome", null, true)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(new SalvarDepartamento("id", "empresa", " ", null, true)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(new SalvarDepartamento("id", "empresa", "x".repeat(151), null, true)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);

        when(repository.empresaExiste("empresa")).thenReturn(false);
        assertThatThrownBy(() -> service.cadastrar(new SalvarDepartamento("id", "empresa", "Nome", null, true)))
                .isInstanceOf(RecursoOrganizacionalNaoEncontradoException.class);

        when(repository.empresaExiste("empresa")).thenReturn(true);
        assertThatThrownBy(() -> service.cadastrar(new SalvarDepartamento("id", "empresa", "Nome", "gerente", true)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);
    }

    @Test
    void atualizacaoValidaGerenteOpcionalESeuVinculo() {
        var repository = mock(DepartamentoAdminRepository.class);
        var service = new AdministrarDepartamentosService(repository);

        service.atualizar(" empresa ", " departamento ",
                new SalvarDepartamento(null, "empresa", " Nome ", " ", true));
        verify(repository).atualizar("empresa", "departamento", "Nome", null, true);

        when(repository.gerenteElegivel("empresa", "departamento", "gerente")).thenReturn(false);
        assertThatThrownBy(() -> service.atualizar("empresa", "departamento",
                new SalvarDepartamento(null, "empresa", "Nome", "gerente", true)))
                .isInstanceOf(DadosOrganizacionaisInvalidosException.class);

        when(repository.gerenteElegivel("empresa", "departamento", "gerente")).thenReturn(true);
        service.atualizar("empresa", "departamento",
                new SalvarDepartamento(null, "empresa", "Nome", "gerente", false));
        verify(repository).atualizar("empresa", "departamento", "Nome", "gerente", false);
    }
}
