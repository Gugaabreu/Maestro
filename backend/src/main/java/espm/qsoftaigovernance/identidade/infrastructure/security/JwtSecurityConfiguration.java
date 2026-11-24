package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.VerificadorSenha;
import jakarta.servlet.Filter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtSecurityConfiguration {

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            AcessoNegadoAuditHandler acessoNegadoAuditHandler,
            @Qualifier("tentativaImportacaoFilter") Filter tentativaImportacaoFilter
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, "/api/login", "/api/refresh", "/api/logout").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/error").permitAll()
                        .requestMatchers("/actuator/metrics", "/actuator/metrics/**", "/actuator/prometheus")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/me/**").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/empresas/*/catalogo-modelos",
                                "/api/v1/empresas/*/catalogo-modelos/**")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.TENANT_ADMIN.name(),
                                PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers("/api/v1/empresas/*/catalogo-modelos/**",
                                "/api/v1/empresas/*/catalogo-modelos")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/*/politicas-ia/**",
                                "/api/v1/empresas/*/politicas-ia")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/*/alertas-finops/**",
                                "/api/v1/empresas/*/alertas-finops")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.MANAGER.name())
                        .requestMatchers("/api/v1/empresas/*/aprendizado/ofertas/pedidos")
                        .hasAnyRole(PapelAcesso.COLLABORATOR.name(), PapelAcesso.MANAGER.name(),
                                PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/*/aprendizado/ofertas",
                                "/api/v1/empresas/*/aprendizado/ofertas/**")
                        .hasAnyRole(PapelAcesso.COLLABORATOR.name(), PapelAcesso.MANAGER.name(),
                                PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/aprendizado/catalogo-eficacia")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/metricas")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.TENANT_ADMIN.name(),
                                PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/metricas/meu-uso")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/perfis-ia/me",
                                "/api/v1/empresas/*/recomendacoes-ia/me")
                        .hasRole(PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/perfil-uso/guia")
                        .hasRole(PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/perfis-ia/distribuicao",
                                "/api/v1/empresas/*/recomendacoes-ia/agregadas")
                        .hasAnyRole(PapelAcesso.TENANT_ADMIN.name(), PapelAcesso.PLATFORM_ADMIN.name(),
                                PapelAcesso.MANAGER.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/processos/*/diagnostico",
                                "/api/v1/empresas/*/oportunidades-recorrencia",
                                "/api/v1/empresas/*/oportunidades-recorrencia/*")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.POST, "/api/v1/empresas/*/oportunidades-recorrencia/simulacao")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/orcamento-executado")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/tokens-fora-politica")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/uso-custo-modelos")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/gastos-estimados-colaboradores")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/resultados-tarefas")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/resultados-tarefas/me")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/meu-uso/chamadas-mensais")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/meu-uso/ferramentas-modelos")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/meu-uso/tokens-por-hora")
                        .hasAnyRole(PapelAcesso.MANAGER.name(), PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/gerencia/detalhes-uso")
                        .hasRole(PapelAcesso.MANAGER.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/adocao-departamentos",
                                "/api/v1/empresas/*/adocao-departamentos/historico")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/ranking", "/api/v1/empresas/*/ranking/pesos")
                        .hasAnyRole(PapelAcesso.TENANT_ADMIN.name(), PapelAcesso.MANAGER.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/ranking/recurrence-settings")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/empresas/*/ranking/me/top-status")
                        .hasRole(PapelAcesso.COLLABORATOR.name())
                        .requestMatchers(HttpMethod.PUT, "/api/v1/empresas/*/ranking/pesos")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.PUT, "/api/v1/empresas/*/ranking/recurrence-settings")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/empresas/*/departamentos/*/funcionarios",
                                "/api/v1/empresas/*/departamentos/*/funcionarios/*",
                                "/api/v1/empresas/*/departamentos/*/funcionarios/*/consumos-ia")
                        .hasRole(PapelAcesso.MANAGER.name())
                        .requestMatchers("/api/v1/admin/pessoas/**", "/api/v1/admin/pessoas",
                                "/api/v1/admin/departamentos/**", "/api/v1/admin/departamentos")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/*/cargos", "/api/v1/empresas/*/cargos/*")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/*/gerentes", "/api/v1/empresas/*/gerentes/*")
                        .hasAnyRole(PapelAcesso.PLATFORM_ADMIN.name(), PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers("/api/v1/empresas/**")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/admin/authentication-events")
                        .hasRole(PapelAcesso.PLATFORM_ADMIN.name())
                        .requestMatchers("/api/v1/finops/alertas/**")
                        .hasRole(PapelAcesso.TENANT_ADMIN.name())
                        .requestMatchers(HttpMethod.GET, "/api/v1/importacoes/**")
                        .hasAnyRole(
                                PapelAcesso.TENANT_ADMIN.name(),
                                PapelAcesso.COLLABORATOR.name(),
                                PapelAcesso.TENANT_USER.name()
                        )
                        .requestMatchers(HttpMethod.POST, "/api/v1/consumos-ia/*/utilidade")
                        .hasRole(PapelAcesso.COLLABORATOR.name())
                        .requestMatchers("/api/v1/importacoes/**", "/api/v1/consumos-ia/**")
                        .hasAnyRole(
                                PapelAcesso.COLLABORATOR.name(),
                                PapelAcesso.TENANT_USER.name()
                        )
                        .anyRequest().denyAll()
                )
                .exceptionHandling(exceptions -> exceptions.accessDeniedHandler(acessoNegadoAuditHandler))
                .addFilterAfter(tentativaImportacaoFilter, AuthorizationFilter.class)
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(
                        jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)
                ));
        return http.build();
    }

    @Bean
    FilterRegistrationBean<Filter> tentativaImportacaoRegistration(
            @Qualifier("tentativaImportacaoFilter") Filter filtro) {
        var registro = new FilterRegistrationBean<>(filtro);
        registro.setEnabled(false); // Executado somente na cadeia autenticada do Spring Security.
        return registro;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecretKey jwtSecretKey(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey secretKey) {
        return NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey secretKey, JwtProperties properties) {
        var decoder = NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                JwtSecurityConfiguration::validarClaimsObrigatorias
        ));
        return decoder;
    }

    private static OAuth2TokenValidatorResult validarClaimsObrigatorias(Jwt jwt) {
        if (!claimsBasicasValidas(jwt)) return tokenInvalido();
        var papeis = jwt.getClaimAsStringList("roles");
        var papel = converterPapel(papeis.getFirst());
        if (papel == null) return tokenInvalido();
        return escopoValido(jwt, papel) ? OAuth2TokenValidatorResult.success() : tokenInvalido();
    }

    private static boolean claimsBasicasValidas(Jwt jwt) {
        var papeis = jwt.getClaimAsStringList("roles");
        return "access".equals(jwt.getClaimAsString("token_use"))
                && jwt.getSubject() != null
                && !jwt.getSubject().isBlank()
                && papeis != null
                && papeis.size() == 1
                && papeis.getFirst() != null;
    }

    private static PapelAcesso converterPapel(String valor) {
        try {
            return PapelAcesso.valueOf(valor);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static boolean escopoValido(Jwt jwt, PapelAcesso papel) {
        var empresaId = jwt.getClaimAsString("company_id");
        return papel == PapelAcesso.PLATFORM_ADMIN
                ? empresaId == null
                : empresaId != null && !empresaId.isBlank();
    }

    private static OAuth2TokenValidatorResult tokenInvalido() {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Claims obrigatórias do token são inválidas", null)
        );
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    VerificadorSenha verificadorSenha(PasswordEncoder passwordEncoder) {
        var hashFalso = passwordEncoder.encode(UUID.randomUUID().toString());
        return (senha, hashOuNulo) -> passwordEncoder.matches(senha, hashOuNulo == null ? hashFalso : hashOuNulo);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
