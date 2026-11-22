package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.GerarLicoesUseCase;
import espm.qsoftaigovernance.aprendizado.application.spi.GeracaoLicoesRepository;
import espm.qsoftaigovernance.aprendizado.application.spi.GeracaoLicoesRepository.Fonte;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;

@Service
public class GeracaoLicoesService implements GerarLicoesUseCase {
    private static final Set<Par> PARES_DO_PILOTO = Set.of(
            new Par("ML-P01", "COLLABORATOR"),
            new Par("ML-G01", "MANAGER"),
            new Par("ML-I02", "TENANT_ADMIN"));

    private final GeracaoLicoesRepository repositorio;
    private final GeradorLicao gerador;
    private final Clock clock;

    public GeracaoLicoesService(GeracaoLicoesRepository repositorio, GeradorLicao gerador, Clock clock) {
        this.repositorio = repositorio;
        this.gerador = gerador;
        this.clock = clock;
    }

    @Override
    public synchronized Resultado gerar(List<Par> pares) {
        if (pares == null || pares.isEmpty() || pares.size() > PARES_DO_PILOTO.size()
                || !PARES_DO_PILOTO.containsAll(pares) || new HashSet<>(pares).size() != pares.size()) {
            throw new AprendizadoException(INVALIDO);
        }
        var porDisponibilidade = pares.stream()
                .map(par -> new Item(par, gerar(par)))
                .collect(Collectors.partitioningBy(Item::disponivel));
        return new Resultado(List.copyOf(porDisponibilidade.get(true)), List.copyOf(porDisponibilidade.get(false)));
    }

    private Situacao gerar(Par par) {
        return repositorio.buscarFonte(par).map(this::gerar).orElse(Situacao.FONTE_INDISPONIVEL);
    }

    private Situacao gerar(Fonte fonte) {
        if (fonte.temVariante()) {
            return Situacao.JA_PUBLICADA;
        }
        GeradorLicao.Resultado variante;
        try {
            variante = gerador.gerar(fonte.par().codigoTecnica(), fonte.par().perfil(), fonte.conteudo());
        } catch (GeradorLicao.Falha falha) {
            return switch (falha.motivo()) {
                case RESPOSTA_INVALIDA -> Situacao.RESPOSTA_INVALIDA;
                case INDISPONIVEL -> Situacao.GERACAO_INDISPONIVEL;
            };
        }
        if (ConformidadeLicao.validar(fonte.conteudo(), variante, fonte.rubrica()).isPresent()) {
            return Situacao.FORA_DA_CURADORIA;
        }
        return switch (repositorio.publicar(fonte, variante, clock.instant())) {
            case INSERIDA -> Situacao.PUBLICADA;
            case JA_PUBLICADA -> Situacao.JA_PUBLICADA;
            case FONTE_INDISPONIVEL -> Situacao.FONTE_INDISPONIVEL;
        };
    }
}
