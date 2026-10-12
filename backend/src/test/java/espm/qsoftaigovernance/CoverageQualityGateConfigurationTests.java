package espm.qsoftaigovernance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

class CoverageQualityGateConfigurationTests {

    private static final BigDecimal MINIMUM_REQUIRED_LINE_COVERAGE = new BigDecimal("0.80");
    private static final BigDecimal MINIMUM_REQUIRED_BRANCH_COVERAGE = new BigDecimal("0.85");
    private static final int MAXIMUM_ALLOWED_METHOD_COMPLEXITY = 10;

    @Test
    void mavenMantemGateDeLinhasAcimaDeOitentaPorCentoSemExclusoes() throws Exception {
        Document pom = readPom();

        BigDecimal configuredMinimum = new BigDecimal(textOfFirst(pom.getDocumentElement(), "coverage.minimum.line"));
        assertThat(configuredMinimum).isGreaterThanOrEqualTo(MINIMUM_REQUIRED_LINE_COVERAGE);

        Element jacocoPlugin = findPlugin(pom, "org.jacoco", "jacoco-maven-plugin");
        assertThat(jacocoPlugin).isNotNull();
        assertThat(jacocoPlugin.getElementsByTagName("excludes").getLength()).isZero();
        assertThat(goals(jacocoPlugin)).contains("prepare-agent", "report", "check");
    }

    @Test
    void githubActionsExecutaVerifyEPublicaRelatorioJacoco() throws IOException {
        Path workflow = Path.of("..", ".github", "workflows", "java-25-build.yml");
        String content = Files.readString(workflow);

        assertThat(content)
                .contains("clean verify")
                .contains("actions/upload-artifact@v4")
                .contains("backend/target/site/jacoco/")
                .contains("backend/target/surefire-reports/");
    }

    @Test
    void mavenMantemGateDeBranchesEmOitentaECincoPorCentoSemExclusoes() throws Exception {
        Document pom = readPom();

        BigDecimal configuredMinimum = new BigDecimal(textOfFirst(
                pom.getDocumentElement(), "coverage.minimum.branch"
        ));
        assertThat(configuredMinimum).isGreaterThanOrEqualTo(MINIMUM_REQUIRED_BRANCH_COVERAGE);

        Element jacocoPlugin = findPlugin(pom, "org.jacoco", "jacoco-maven-plugin");
        assertThat(jacocoPlugin).isNotNull();
        assertThat(jacocoPlugin.getElementsByTagName("excludes").getLength()).isZero();
        assertThat(jacocoPlugin.getTextContent()).contains("BRANCH", "${coverage.minimum.branch}");
    }

    @Test
    void mavenReprovaMetodoComComplexidadeAcimaDeDez() throws Exception {
        Document pom = readPom();

        int configuredMaximum = Integer.parseInt(textOfFirst(
                pom.getDocumentElement(), "complexity.maximum.method"
        ));
        assertThat(configuredMaximum).isLessThanOrEqualTo(MAXIMUM_ALLOWED_METHOD_COMPLEXITY);

        Element jacocoPlugin = findPlugin(pom, "org.jacoco", "jacoco-maven-plugin");
        assertThat(jacocoPlugin).isNotNull();
        assertThat(jacocoPlugin.getTextContent())
                .contains("METHOD", "COMPLEXITY", "TOTALCOUNT", "${complexity.maximum.method}");
    }

    private static Document readPom() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(Path.of("pom.xml").toFile());
    }

    private static Element findPlugin(Document pom, String groupId, String artifactId) {
        NodeList plugins = pom.getElementsByTagName("plugin");
        for (int index = 0; index < plugins.getLength(); index++) {
            Element plugin = (Element) plugins.item(index);
            if (groupId.equals(textOfFirst(plugin, "groupId"))
                    && artifactId.equals(textOfFirst(plugin, "artifactId"))) {
                return plugin;
            }
        }
        return null;
    }

    private static String goals(Element plugin) {
        NodeList goals = plugin.getElementsByTagName("goal");
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < goals.getLength(); index++) {
            result.append(goals.item(index).getTextContent().trim()).append(' ');
        }
        return result.toString();
    }

    private static String textOfFirst(Element parent, String tagName) {
        NodeList nodes = parent.getElementsByTagName(tagName);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
    }
}
