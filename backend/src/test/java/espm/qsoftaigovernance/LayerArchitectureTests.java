package espm.qsoftaigovernance;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(
        packages = "espm.qsoftaigovernance",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class LayerArchitectureTests {

    private static final String PACOTE_BASE = "espm.qsoftaigovernance.";

    @ArchTest
    static final ArchRule MODULOS_NAO_DEVEM_TER_CICLOS = slices()
            .matching("espm.qsoftaigovernance.(*)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule CAMADAS_DEVEM_RESPEITAR_O_FLUXO = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Interfaces").definedBy("..interfaces..")
            .layer("Application").definedBy("..application..")
            .layer("Domain").definedBy("..domain..")
            .layer("Infrastructure").definedBy("..infrastructure..")
            .whereLayer("Interfaces").mayNotBeAccessedByAnyLayer()
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Interfaces", "Infrastructure")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Infrastructure")
            .whereLayer("Infrastructure").mayNotBeAccessedByAnyLayer();

    @ArchTest
    static final ArchRule CLASSES_DOS_MODULOS_DEVEM_PERTENCER_A_UMA_CAMADA = classes()
            .that().resideInAPackage("espm.qsoftaigovernance.*..")
            .and().doNotHaveSimpleName("package-info")
            .should().resideInAnyPackage(
                    "..interfaces..",
                    "..application..",
                    "..domain..",
                    "..infrastructure.."
            );

    @ArchTest
    static final ArchRule DOMINIO_NAO_DEVE_DEPENDER_DE_CAMADAS_EXTERNAS = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..application..",
                    "..interfaces..",
                    "..infrastructure..",
                    "org.springframework..",
                    "jakarta.."
            );

    @ArchTest
    static final ArchRule APLICACAO_NAO_DEVE_DEPENDER_DE_ADAPTADORES = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..interfaces..",
                    "..infrastructure.."
            );

    @ArchTest
    static final ArchRule INTERFACES_NAO_DEVEM_DEPENDER_DE_INFRAESTRUTURA = noClasses()
            .that().resideInAPackage("..interfaces..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule CONTROLLERS_DEVEM_FICAR_EM_INTERFACES = classes()
            .that().areAnnotatedWith(RestController.class)
            .should().resideInAPackage("..interfaces..");

    @ArchTest
    static final ArchRule ENTIDADES_JPA_DEVEM_FICAR_EM_INFRAESTRUTURA = classes()
            .that().areAnnotatedWith(Entity.class)
            .should().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule CONTROLLERS_DEVEM_DECLARAR_O_ESTEREOTIPO_HTTP = classes()
            .that().haveSimpleNameEndingWith("Controller")
            .should().beAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule CONTEXTOS_DEVEM_USAR_APENAS_CONTRATOS_PUBLICOS = classes()
            .that().resideInAPackage("espm.qsoftaigovernance.*..")
            .should(acessarOutroContextoSomentePelaAplicacaoPublica());

    private static ArchCondition<JavaClass> acessarOutroContextoSomentePelaAplicacaoPublica() {
        return new ArchCondition<>("acessar outros contextos somente por contratos públicos de application") {
            @Override
            public void check(JavaClass origem, ConditionEvents eventos) {
                String contextoOrigem = contextoDe(origem.getPackageName());
                for (Dependency dependencia : origem.getDirectDependenciesFromSelf()) {
                    JavaClass destino = dependencia.getTargetClass();
                    String contextoDestino = contextoDe(destino.getPackageName());
                    if (contextoDestino == null || contextoDestino.equals(contextoOrigem)) {
                        continue;
                    }

                    String pacotePublico = PACOTE_BASE + contextoDestino + ".application";
                    boolean contratoPublico = destino.getPackageName().equals(pacotePublico);
                    eventos.add(new SimpleConditionEvent(
                            dependencia,
                            contratoPublico,
                            dependencia.getDescription()
                                    + " deve apontar para " + pacotePublico
                                    + ", sem acessar internals, SPIs, domínio ou adaptadores do outro contexto"
                    ));
                }
            }
        };
    }

    private static String contextoDe(String pacote) {
        if (!pacote.startsWith(PACOTE_BASE)) {
            return null;
        }
        String relativo = pacote.substring(PACOTE_BASE.length());
        int fimDoContexto = relativo.indexOf('.');
        return fimDoContexto < 0 ? null : relativo.substring(0, fimDoContexto);
    }
}
