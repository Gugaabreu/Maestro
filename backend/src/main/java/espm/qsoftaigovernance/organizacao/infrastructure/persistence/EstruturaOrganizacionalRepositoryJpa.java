package espm.qsoftaigovernance.organizacao.infrastructure.persistence;

import espm.qsoftaigovernance.organizacao.application.ConflitoOrganizacionalException;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Colaborador;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import espm.qsoftaigovernance.organizacao.application.spi.EstruturaOrganizacionalRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import java.util.function.Supplier;

@Repository
public class EstruturaOrganizacionalRepositoryJpa implements EstruturaOrganizacionalRepository {

    private final EmpresaSpringDataRepository empresas;
    private final DepartamentoSpringDataRepository departamentos;
    private final CargoSpringDataRepository cargos;
    private final ColaboradorSpringDataRepository colaboradores;

    public EstruturaOrganizacionalRepositoryJpa(
            EmpresaSpringDataRepository empresas,
            DepartamentoSpringDataRepository departamentos,
            CargoSpringDataRepository cargos,
            ColaboradorSpringDataRepository colaboradores
    ) {
        this.empresas = empresas;
        this.departamentos = departamentos;
        this.cargos = cargos;
        this.colaboradores = colaboradores;
    }

    @Override
    public Empresa criarEmpresa(String id, String nome, String setor, String porte, int quantidadeColaboradores) {
        rejeitarIdentificadorExistente(empresas.existsById(id));
        return persistir(() -> mapear(empresas.saveAndFlush(
                new EmpresaJpaEntity(id, nome, setor, porte, quantidadeColaboradores)
        )));
    }

    @Override
    public Empresa atualizarEmpresa(String id, String nome, String setor, String porte, int quantidadeColaboradores) {
        var empresa = empresas.findById(id).orElseThrow(() -> naoEncontrado("Empresa"));
        empresa.atualizar(nome, setor, porte, quantidadeColaboradores);
        return persistir(() -> mapear(empresas.saveAndFlush(empresa)));
    }

    @Override
    public Optional<Empresa> consultarEmpresa(String id) {
        return empresas.findById(id).map(EstruturaOrganizacionalRepositoryJpa::mapear);
    }

    @Override
    public List<Empresa> listarEmpresas() {
        return empresas.findAll(org.springframework.data.domain.Sort.by("nome")).stream()
                .map(EstruturaOrganizacionalRepositoryJpa::mapear)
                .toList();
    }

    @Override
    public void excluirEmpresa(String id) {
        if (!empresas.existsById(id)) {
            throw naoEncontrado("Empresa");
        }
        persistir(() -> {
            empresas.deleteById(id);
            empresas.flush();
            return null;
        });
    }

    @Override
    public Departamento criarDepartamento(String empresaId, String id, String nome) {
        var empresa = empresa(empresaId);
        rejeitarIdentificadorExistente(departamentos.existsById(id));
        return persistir(() -> mapear(departamentos.saveAndFlush(new DepartamentoJpaEntity(id, empresa, nome))));
    }

    @Override
    public Departamento atualizarDepartamento(String empresaId, String id, String nome) {
        var departamento = departamentos.findByIdAndEmpresa_Id(id, empresaId)
                .orElseThrow(() -> naoEncontrado("Departamento"));
        departamento.atualizarNome(nome);
        return persistir(() -> mapear(departamentos.saveAndFlush(departamento)));
    }

    @Override
    public Optional<Departamento> consultarDepartamento(String empresaId, String id) {
        return departamentos.findByIdAndEmpresa_Id(id, empresaId)
                .map(EstruturaOrganizacionalRepositoryJpa::mapear);
    }

    @Override
    public Cargo criarCargo(String empresaId, String id, String nome) {
        var empresa = empresa(empresaId);
        rejeitarIdentificadorExistente(cargos.existsById(id));
        return persistir(() -> mapear(cargos.saveAndFlush(new CargoJpaEntity(id, empresa, nome))));
    }

    @Override
    public Cargo atualizarCargo(String empresaId, String id, String nome) {
        var cargo = cargos.findByIdAndEmpresa_Id(id, empresaId)
                .orElseThrow(() -> naoEncontrado("Cargo"));
        cargo.atualizarNome(nome);
        return persistir(() -> {
            var atualizado = cargos.saveAndFlush(cargo);
            colaboradores.atualizarNomeCargoLegado(empresaId, id, nome);
            return mapear(atualizado);
        });
    }

    @Override
    public Optional<Cargo> consultarCargo(String empresaId, String id) {
        return cargos.findByIdAndEmpresa_Id(id, empresaId).map(EstruturaOrganizacionalRepositoryJpa::mapear);
    }

    @Override
    public Colaborador criarColaborador(
            String empresaId,
            String id,
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
        var empresa = empresa(empresaId);
        var departamento = departamento(empresaId, departamentoId);
        var cargo = cargo(empresaId, cargoId);
        rejeitarIdentificadorExistente(colaboradores.existsById(id));
        return persistir(() -> mapear(colaboradores.saveAndFlush(new ColaboradorJpaEntity(
                id, empresa, departamento, cargo, senioridade, dataContratacao, centroCusto, ativo
        ))));
    }

    @Override
    public Colaborador atualizarColaborador(
            String empresaId,
            String id,
            String departamentoId,
            String cargoId,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
        var colaborador = colaboradores.findByIdAndEmpresa_Id(id, empresaId)
                .orElseThrow(() -> naoEncontrado("Colaborador"));
        colaborador.atualizar(
                departamento(empresaId, departamentoId),
                cargo(empresaId, cargoId),
                senioridade,
                dataContratacao,
                centroCusto,
                ativo
        );
        return persistir(() -> mapear(colaboradores.saveAndFlush(colaborador)));
    }

    @Override
    public Optional<Colaborador> consultarColaborador(String empresaId, String id) {
        return colaboradores.findByIdAndEmpresa_Id(id, empresaId)
                .map(EstruturaOrganizacionalRepositoryJpa::mapear);
    }

    private EmpresaJpaEntity empresa(String id) {
        return empresas.findById(id).orElseThrow(() -> naoEncontrado("Empresa"));
    }

    private DepartamentoJpaEntity departamento(String empresaId, String id) {
        var departamento = departamentos.findByIdAndEmpresa_Id(id, empresaId)
                .orElseThrow(() -> naoEncontrado("Departamento"));
        if (!departamento.isAtivo()) {
            throw new ConflitoOrganizacionalException();
        }
        return departamento;
    }

    private CargoJpaEntity cargo(String empresaId, String id) {
        return cargos.findByIdAndEmpresa_Id(id, empresaId).orElseThrow(() -> naoEncontrado("Cargo"));
    }

    private static Empresa mapear(EmpresaJpaEntity empresa) {
        return new Empresa(
                empresa.getId(), empresa.getNome(), empresa.getSetor(), empresa.getPorte(),
                empresa.getQuantidadeColaboradores()
        );
    }

    private static Departamento mapear(DepartamentoJpaEntity departamento) {
        return new Departamento(departamento.getId(), departamento.getNome(), mapear(departamento.getEmpresa()));
    }

    private static Cargo mapear(CargoJpaEntity cargo) {
        return new Cargo(cargo.getId(), cargo.getNome(), mapear(cargo.getEmpresa()));
    }

    private static Colaborador mapear(ColaboradorJpaEntity colaborador) {
        var empresa = mapear(colaborador.getEmpresa());
        var cargo = colaborador.getCargoReferencia() == null
                ? new Cargo(null, colaborador.getCargo(), empresa)
                : mapear(colaborador.getCargoReferencia());
        return new Colaborador(
                colaborador.getId(), empresa, mapear(colaborador.getDepartamento()), cargo,
                colaborador.getSenioridade(), colaborador.getDataContratacao(),
                colaborador.getCentroCusto(), colaborador.isAtivo()
        );
    }

    private static RecursoOrganizacionalNaoEncontradoException naoEncontrado(String recurso) {
        return new RecursoOrganizacionalNaoEncontradoException(recurso);
    }

    private static void rejeitarIdentificadorExistente(boolean existe) {
        if (existe) {
            throw new ConflitoOrganizacionalException();
        }
    }

    private static <T> T persistir(Supplier<T> operacao) {
        try {
            return operacao.get();
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitoOrganizacionalException(exception);
        }
    }
}
