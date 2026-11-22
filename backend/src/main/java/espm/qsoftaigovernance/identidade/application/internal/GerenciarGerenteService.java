package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase;
import espm.qsoftaigovernance.identidade.application.GerenteConflitoException;
import espm.qsoftaigovernance.identidade.application.GerenteInvalidoException;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.ConflitoOrganizacionalException;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.time.Clock;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class GerenciarGerenteService implements GerenciarGerenteUseCase {

    private final UsuarioAdministracaoRepository usuarios;
    private final GerenciaOrganizacionalUseCase organizacao;
    private final Clock clock;

    public GerenciarGerenteService(
            UsuarioAdministracaoRepository usuarios,
            GerenciaOrganizacionalUseCase organizacao,
            Clock clock
    ) {
        this.usuarios = usuarios;
        this.organizacao = organizacao;
        this.clock = clock;
    }

    @Override
    @Transactional
    public GerenteDetalhe promover(String empresaId, PromoverGerente comando) {
        if (comando == null || comando.funcionarioId() == null || comando.funcionarioId().isBlank()) {
            throw new GerenteInvalidoException("O funcionário que será promovido é obrigatório");
        }
        var usuario = usuarios.consultar(empresaId, comando.funcionarioId())
                .orElseThrow(UsuarioNaoEncontradoException::new);
        if (!usuario.ativo()) {
            throw new GerenteInvalidoException("Somente um funcionário ativo pode ser promovido a gerente");
        }
        if (usuario.perfil() != PapelAcesso.COLLABORATOR
                && usuario.perfil() != PapelAcesso.TENANT_USER) {
            throw new GerenteConflitoException("Somente COLLABORATOR pode ser promovido a gerente");
        }
        try {
            var gerente = organizacao.promover(empresaId, usuario.id(), comando.principal());
            var atualizado = usuarios.alterarPerfil(empresaId, usuario.id(), PapelAcesso.MANAGER);
            usuarios.revogarRefreshTokens(usuario.id(), clock.instant());
            return detalhar(atualizado, gerente);
        } catch (ConflitoOrganizacionalException exception) {
            throw new GerenteConflitoException(exception);
        }
    }

    @Override
    @Transactional
    public GerenteDetalhe atualizar(String empresaId, String gerenteId, AtualizarGerente comando) {
        if (comando == null || comando.departamentoId() == null || comando.departamentoId().isBlank()) {
            throw new GerenteInvalidoException("O departamento de destino é obrigatório");
        }
        var usuario = usuarios.consultar(empresaId, gerenteId).orElseThrow(UsuarioNaoEncontradoException::new);
        if (!usuario.ativo() || usuario.perfil() != PapelAcesso.MANAGER) {
            throw new UsuarioNaoEncontradoException();
        }
        try {
            return detalhar(usuario, organizacao.atualizar(
                    empresaId, gerenteId, comando.departamentoId(), comando.principal()
            ));
        } catch (ConflitoOrganizacionalException exception) {
            throw new GerenteConflitoException(exception);
        }
    }

    @Override
    @Transactional
    public void despromover(String empresaId, String gerenteId) {
        var usuario = usuarios.consultar(empresaId, gerenteId)
                .orElseThrow(UsuarioNaoEncontradoException::new);
        if (usuario.perfil() != PapelAcesso.MANAGER) {
            throw new GerenteConflitoException("Somente MANAGER pode ser despromovido para COLLABORATOR");
        }
        try {
            organizacao.despromover(empresaId, gerenteId);
        } catch (RecursoOrganizacionalNaoEncontradoException ignored) {
            // Repara cadastros legados cujo papel MANAGER foi gravado sem o vínculo organizacional.
        }
        usuarios.alterarPerfil(empresaId, gerenteId, PapelAcesso.COLLABORATOR);
        usuarios.revogarRefreshTokens(gerenteId, clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GerenteDetalhe> consultar(String empresaId, String gerenteId) {
        var gerente = organizacao.consultar(empresaId, gerenteId);
        var usuario = usuarios.consultar(empresaId, gerenteId);
        if (gerente.isEmpty() && usuario.filter(item -> item.perfil() == PapelAcesso.MANAGER).isEmpty()) {
            return Optional.empty();
        }
        if (gerente.isEmpty() || usuario.isEmpty() || usuario.orElseThrow().perfil() != PapelAcesso.MANAGER) {
            throw new UsuarioNaoEncontradoException();
        }
        return Optional.of(detalhar(usuario.orElseThrow(), gerente.orElseThrow()));
    }

    @Override
    @Transactional(readOnly = true)
    public PaginaGerentes listar(String empresaId, String departamentoId, int pagina, int tamanho) {
        var resultado = organizacao.listar(empresaId, departamentoId, pagina, tamanho);
        var usuariosPorId = usuarios.consultarTodos(
                empresaId,
                resultado.itens().stream().map(item -> item.funcionario().id()).toList()
        ).stream().collect(Collectors.toMap(UsuarioAdministracaoRepository.Usuario::id, Function.identity()));
        var itens = resultado.itens().stream().map(gerente -> {
            var usuario = Optional.ofNullable(usuariosPorId.get(gerente.funcionario().id()))
                    .orElseThrow(UsuarioNaoEncontradoException::new);
            if (usuario.perfil() != PapelAcesso.MANAGER) {
                throw new UsuarioNaoEncontradoException();
            }
            return detalhar(usuario, gerente);
        }).toList();
        return new PaginaGerentes(
                itens, resultado.pagina(), resultado.tamanho(),
                resultado.totalElementos(), resultado.totalPaginas()
        );
    }

    private static GerenteDetalhe detalhar(
            UsuarioAdministracaoRepository.Usuario usuario,
            GerenciaOrganizacionalUseCase.Gerente gerente
    ) {
        var funcionario = gerente.funcionario();
        return new GerenteDetalhe(
                funcionario.id(), usuario.email(), funcionario.empresa(), funcionario.departamento(),
                funcionario.cargo(), funcionario.senioridade(), funcionario.dataContratacao(),
                funcionario.centroCusto(), usuario.ativo(), gerente.principal(), usuario.perfil()
        );
    }
}
