package espm.qsoftaigovernance;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import com.tngtech.archunit.core.importer.ImportOption;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class QsoftAiGovernanceApplicationTests {

    private static final ApplicationModules MODULES =
            ApplicationModules.of(QsoftAiGovernanceApplication.class, new ImportOption.DoNotIncludeTests());

    @Test
    void contextLoads() {
    }

    @Test
    void verifiesModularStructure() {
        MODULES.verify();
    }

    @Test
    void recognizesExpectedBusinessModules() {
        assertThat(MODULES.stream().map(module -> module.getDisplayName()))
                .containsExactlyInAnyOrder(
                        "Identidade e Acesso",
                        "Organização",
                        "Ingestão de Dados",
                        "Gateway de IA",
                        "Governança e FinOps",
                        "Métricas e Maturidade",
                        "AI Credits",
                        "Dashboards e Relatórios",
                        "Aprendizado e Microlearning"
                );
    }

    @Test
    void restrictsDependenciesAccordingToTheArchitectureMatrix() {
        var expectedDependencies = Map.of(
                "identidade", Set.of("organizacao::api"),
                "organizacao", Set.<String>of(),
                "ingestao", Set.of("organizacao::api", "identidade::api", "governanca::api"),
                "gatewayia", Set.of("identidade::api", "organizacao::api", "governanca::api"),
                "governanca", Set.of("identidade::api"),
                "metricas", Set.of("organizacao::api", "identidade::api"),
                "creditos", Set.of("metricas::api"),
                "dashboards", Set.of("metricas::api", "governanca::api", "creditos::api", "identidade::api", "aprendizado::api"),
                "aprendizado", Set.of("metricas::api", "governanca::api", "gatewayia::api", "organizacao::api", "identidade::api")
        );

        expectedDependencies.forEach((moduleName, dependencies) ->
                assertThat(declaredAllowedDependencies(moduleName))
                        .as("dependências permitidas do módulo %s", moduleName)
                        .containsExactlyInAnyOrderElementsOf(dependencies)
        );
    }

    private static String[] declaredAllowedDependencies(String moduleName) {
        try {
            var packageInfo = Class.forName(
                    "espm.qsoftaigovernance.%s.package-info".formatted(moduleName)
            );
            var moduleDeclaration = packageInfo.getPackage().getAnnotation(ApplicationModule.class);

            assertThat(moduleDeclaration)
                    .as("declaração do módulo %s", moduleName)
                    .isNotNull();

            return moduleDeclaration.allowedDependencies();
        } catch (ClassNotFoundException exception) {
            throw new AssertionError("Módulo não encontrado: " + moduleName, exception);
        }
    }

}
