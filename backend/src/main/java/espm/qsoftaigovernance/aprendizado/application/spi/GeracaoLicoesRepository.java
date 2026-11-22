package espm.qsoftaigovernance.aprendizado.application.spi;

import espm.qsoftaigovernance.aprendizado.application.GerarLicoesUseCase.Par;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface GeracaoLicoesRepository {
    record Fonte(UUID licaoId, UUID tecnicaId, String versao, Par par, GeradorLicao.LicaoMestra conteudo,
                 Rubrica rubrica, boolean temVariante) { }

    enum Publicacao { INSERIDA, JA_PUBLICADA, FONTE_INDISPONIVEL }

    Optional<Fonte> buscarFonte(Par par);

    Publicacao publicar(Fonte fonte, GeradorLicao.Resultado variante, Instant geradaEm);
}
