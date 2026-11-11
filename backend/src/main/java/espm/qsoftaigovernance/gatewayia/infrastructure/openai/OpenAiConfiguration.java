package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OpenAiProperties.class)
class OpenAiConfiguration {

    @Bean(destroyMethod = "shutdown")
    HttpClient openAiHttpClient(OpenAiProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .build();
    }

    @Bean
    OpenAiResponsesAdapter openAiResponsesAdapter(
            OpenAiProperties properties,
            @Qualifier("openAiHttpClient") HttpClient httpClient
    ) {
        return new OpenAiResponsesAdapter(properties, JsonMapper.builder().build(), httpClient);
    }
}
