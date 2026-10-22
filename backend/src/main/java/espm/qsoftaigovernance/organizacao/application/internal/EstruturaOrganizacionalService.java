package espm.qsoftaigovernance.organizacao.application.internal;

import espm.qsoftaigovernance.organizacao.application.DadosOrganizacionaisInvalidosException;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.spi.EstruturaOrganizacionalRepository;
import espm.qsoftaigovernance.organizacao.domain.NormalizacaoNomeOrganizacional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

@Service
public class EstruturaOrganizacionalService implements EstruturaOrganizacionalUseCase {

    private final EstruturaOrganizacionalRepository repository;

    public EstruturaOrganizacionalService(EstruturaOrganizacionalRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Empresa cadastrarEmpresa(EmpresaEntrada entrada) {
        if (entrada == null) {
            throw invalido("Os dados da empresa são obrigatórios");
        }
        return repository.criarEmpresa(
                identificador(entrada.id(), "empresa"),
                texto(entrada.nome(), "nome da empresa", 200),
                texto(entrada.setor(), "setor", 150),
                texto(entrada.porte(), "porte", 50),
                quantidade(entrada.quantidadeColaboradores())
        );
    }

    @Override
    @Transactional
    public Empresa atualizarEmpresa(String empresaId, EmpresaAlteracao alteracao) {
        if (alteracao == null) {
            throw invalido("Os dados da empresa são obrigatórios");
        }
        return repository.atualizarEmpresa(
                identificador(empresaId, "empresa"),
                texto(alteracao.nome(), "nome da empresa", 200),
                texto(alteracao.setor(), "setor", 150),
                texto(alteracao.porte(), "porte", 50),
                quantidade(alteracao.quantidadeColaboradores())
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Empresa> consultarEmpresa(String empresaId) {
        return repository.consultarEmpresa(identificador(empresaId, "empresa"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Empresa> listarEmpresas() {
        return repository.listarEmpresas();
    }

    @Override
    @Transactional
    public void excluirEmpresa(String empresaId) {
        repository.excluirEmpresa(identificador(empresaId, "empresa"));
    }

    @Override
    @Transactional
    public Departamento cadastrarDepartamento(String empresaId, DepartamentoEntrada entrada) {
        if (entrada == null) {
            throw invalido("Os dados do departamento são obrigatórios");
        }
        return repository.criarDepartamento(
                identificador(empresaId, "empresa"),
                identificador(entrada.id(), "departamento"),
                nomeOrganizacional(entrada.nome(), "nome do departamento")
        );
    }

    @Override
    @Transactional
    public Departamento atualizarDepartamento(String empresaId, String departamentoId, NomeAlteracao alteracao) {
        return repository.atualizarDepartamento(
                identificador(empresaId, "empresa"),
                identificador(departamentoId, "departamento"),
                nome(alteracao, "departamento")
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Departamento> consultarDepartamento(String empresaId, String departamentoId) {
        return repository.consultarDepartamento(
                identificador(empresaId, "empresa"), identificador(departamentoId, "departamento")
        );
    }

    @Override
    @Transactional
    public Cargo cadastrarCargo(String empresaId, CargoEntrada entrada) {
        if (entrada == null) {
            throw invalido("Os dados do cargo são obrigatórios");
        }
        return repository.criarCargo(
                identificador(empresaId, "empresa"),
                identificador(entrada.id(), "cargo"),
                nomeOrganizacional(entrada.nome(), "nome do cargo")
        );
    }

    @Override
    @Transactional
    public Cargo atualizarCargo(String empresaId, String cargoId, NomeAlteracao alteracao) {
        return repository.atualizarCargo(
                identificador(empresaId, "empresa"), identificador(cargoId, "cargo"), nome(alteracao, "cargo")
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Cargo> consultarCargo(String empresaId, String cargoId) {
        return repository.consultarCargo(
                identificador(empresaId, "empresa"), identificador(cargoId, "cargo")
        );
    }

    @Override
    @Transactional
    public Colaborador cadastrarColaborador(String empresaId, ColaboradorEntrada entrada) {
        if (entrada == null) {
            throw invalido("Os dados do colaborador são obrigatórios");
        }
        return repository.criarColaborador(
                identificador(empresaId, "empresa"),
                identificador(entrada.id(), "colaborador"),
                identificador(entrada.departamentoId(), "departamento"),
                identificador(entrada.cargoId(), "cargo"),
                texto(entrada.senioridade(), "senioridade", 50),
                data(entrada.dataContratacao()),
                opcional(entrada.centroCusto(), 100),
                entrada.ativo()
        );
    }

    @Override
    @Transactional
    public Colaborador atualizarColaborador(String empresaId, String colaboradorId, ColaboradorAlteracao alteracao) {
        if (alteracao == null) {
            throw invalido("Os dados do colaborador são obrigatórios");
        }
        return repository.atualizarColaborador(
                identificador(empresaId, "empresa"),
                identificador(colaboradorId, "colaborador"),
                identificador(alteracao.departamentoId(), "departamento"),
                identificador(alteracao.cargoId(), "cargo"),
                texto(alteracao.senioridade(), "senioridade", 50),
                data(alteracao.dataContratacao()),
                opcional(alteracao.centroCusto(), 100),
                alteracao.ativo()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Colaborador> consultarColaborador(String empresaId, String colaboradorId) {
        return repository.consultarColaborador(
                identificador(empresaId, "empresa"), identificador(colaboradorId, "colaborador")
        );
    }

    private static String nome(NomeAlteracao alteracao, String recurso) {
        if (alteracao == null) {
            throw invalido("Os dados do " + recurso + " são obrigatórios");
        }
        return nomeOrganizacional(alteracao.nome(), "nome do " + recurso);
    }

    private static String nomeOrganizacional(String valor, String descricao) {
        if (valor == null || valor.isBlank()) {
            throw invalido("O " + descricao + " é obrigatório");
        }
        var normalizado = NormalizacaoNomeOrganizacional.removerEspacosDeBorda(valor);
        if (normalizado.length() > 150) {
            throw invalido("O " + descricao + " excede 150 caracteres");
        }
        return normalizado;
    }

    private static String identificador(String valor, String nome) {
        return texto(valor, "identificador da " + nome, 64);
    }

    private static String texto(String valor, String nome, int maximo) {
        if (valor == null || valor.isBlank()) {
            throw invalido("O " + nome + " é obrigatório");
        }
        var normalizado = valor.strip();
        if (normalizado.length() > maximo) {
            throw invalido("O " + nome + " excede " + maximo + " caracteres");
        }
        return normalizado;
    }

    private static String opcional(String valor, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        var normalizado = valor.strip();
        if (normalizado.length() > maximo) {
            throw invalido("O centro de custo excede " + maximo + " caracteres");
        }
        return normalizado;
    }

    private static int quantidade(Integer valor) {
        if (valor == null || valor < 0) {
            throw invalido("A quantidade de colaboradores deve ser zero ou positiva");
        }
        return valor;
    }

    private static LocalDate data(LocalDate valor) {
        if (valor == null) {
            throw invalido("A data de contratação é obrigatória");
        }
        return valor;
    }

    private static DadosOrganizacionaisInvalidosException invalido(String mensagem) {
        return new DadosOrganizacionaisInvalidosException(mensagem);
    }
}
