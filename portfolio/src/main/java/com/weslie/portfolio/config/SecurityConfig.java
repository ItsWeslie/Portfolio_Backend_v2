package com.weslie.portfolio.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.weslie.portfolio.repository.AdminRepo;
import com.weslie.portfolio.security.AdminDetailsService;
import com.weslie.portfolio.security.SecurityErrorHandler;
import io.github.bucket4j.Bucket;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import static com.weslie.portfolio.api.APIConstants.*;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.security.authorization.AuthorityAuthorizationManager.hasRole;
import static org.springframework.security.authorization.AuthorizationManagers.allOf;
import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain security(HttpSecurity http, SecurityErrorHandler errors, AdminRepo admins,
                                 SecurityContextRepository contexts, CsrfTokenRepository tokens,
                                 UrlBasedCorsConfigurationSource corsSource) {
        var publicChat = pathPattern(POST, WESMIND + "/chat");

        return http
                .cors(cors -> cors.configurationSource(corsSource))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(tokens)
                        .ignoringRequestMatchers(publicChat))
                .securityContext(context -> context
                        .securityContextRepository(contexts))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(GET, "/actuator/health", PORTFOLIO, PUBLIC_PROJECT + "/{slug}",
                                PUBLIC_MEDIA + "/{id}", LEGACY_PUBLIC_MEDIA + "/{id}", AUTH + "/csrf")
                        .permitAll()
                        .requestMatchers(GET, PUBLIC_API + "/profile", PUBLIC_API + "/projects",
                                PUBLIC_API + "/projects/{slug}", PUBLIC_API + "/technologies",
                                PUBLIC_API + "/certifications", PUBLIC_API + "/experiences",
                                PUBLIC_API + "/education", PUBLIC_API + "/resume").permitAll()
                        .requestMatchers(POST, AUTH + "/login").permitAll()
                        .requestMatchers(publicChat).permitAll()
                        .requestMatchers(ADMIN + "/**").access(allOf(hasRole("ADMIN"), enabledAdmin(admins)))
                        .anyRequest().denyAll())
                .build();
    }

    // A disabled or deleted administrator must also lose access through existing sessions.
    private AuthorizationManager<RequestAuthorizationContext> enabledAdmin(AdminRepo admins) {
        return (authentication, context) -> {
            boolean enabled = admins.existsByEmailAndEnabledTrue(Objects
                    .requireNonNull(authentication.get()).getName());
            if (!enabled) {
                assert context != null;
                var session = context.getRequest().getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            }
            return new AuthorizationDecision(enabled);
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationManager authenticationManager(AdminDetailsService users, PasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SessionAuthenticationStrategy sessionStrategy(CsrfTokenRepository tokens) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(tokens)));
    }

    @Bean
    LoadingCache<String, Bucket> loginBuckets() {
        return Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterAccess(Duration.ofMinutes(5))
                .build(ip -> Bucket
                        .builder()
                        .addLimit(limit -> limit
                                .capacity(5)
                                .refillIntervally(5, Duration.ofMinutes(1)))
                        .build());
    }

    @Bean
    UrlBasedCorsConfigurationSource corsSource(@Value("${studio.allowed-origins}") List<String> origins) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowCredentials(true);
        cors.validateAllowCredentials();
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "X-CSRF-TOKEN"));
        cors.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Content-Disposition"));

        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(BASE_URL + "/**", cors);
        return source;
    }
}
