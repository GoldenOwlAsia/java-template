package com.goldenowl.springboottemplate.auth.config;

import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.filter.JwtBlacklistFilter;
import com.goldenowl.springboottemplate.auth.handler.JsonAccessDeniedHandler;
import com.goldenowl.springboottemplate.auth.handler.JsonAuthenticationEntryPoint;
import com.goldenowl.springboottemplate.auth.handler.OAuth2LoginFailureHandler;
import com.goldenowl.springboottemplate.auth.handler.OAuth2LoginSuccessHandler;
import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.service.CustomOAuth2UserService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@RequiredArgsConstructor
@EnableMethodSecurity
@EnableConfigurationProperties(OAuth2Properties.class)
public class SecurityConfig {

  private final CustomOAuth2UserService customOAuth2UserService;

  private final OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

  private final OAuth2LoginFailureHandler oauth2LoginFailureHandler;

  private final JwtDecoder jwtDecoder;

  private final JwtBlacklistFilter jwtBlacklistFilter;

  private final JsonAuthenticationEntryPoint authenticationEntryPoint;

  private final JsonAccessDeniedHandler accessDeniedHandler;

  private final Environment environment;

  private static final String PUBLIC_AUTH_PATHS = "/api/v1/auth/**";

  private static final String[] API_DOCS_PATHS = {
    "/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html"
  };

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        // CSRF is off, so never let a session cookie authenticate. The session only carries
        // OAuth2 authorization requests; every API call authenticates with a Bearer JWT.
        .securityContext(
            context ->
                context.securityContextRepository(new RequestAttributeSecurityContextRepository()))
        .authorizeHttpRequests(
            auth -> {
              auth.requestMatchers(
                      "/",
                      PUBLIC_AUTH_PATHS,
                      "/actuator/health",
                      "/actuator/health/**",
                      "/oauth2/**",
                      "/login/oauth2/code/*")
                  .permitAll();

              // Public exactly when springdoc serves them (dev only, see application-dev.yml).
              if (environment.getProperty("springdoc.api-docs.enabled", Boolean.class, false)) {
                auth.requestMatchers(API_DOCS_PATHS).permitAll();
              }

              // management.server.port is internal-only (never published), so it needs no auth;
              // scrapers such as Prometheus cannot hold a 15-minute JWT anyway.
              Integer managementPort =
                  environment.getProperty("management.server.port", Integer.class);
              Integer serverPort = environment.getProperty("server.port", Integer.class, 8080);
              if (managementPort != null
                  && managementPort > 0
                  && !managementPort.equals(serverPort)) {
                auth.requestMatchers(request -> request.getLocalPort() == managementPort)
                    .permitAll();
              }

              // Same port as the API (MANAGEMENT_PORT unset): metrics are admin-only.
              auth.requestMatchers("/actuator/**", "/api/debug/**")
                  .hasRole("ADMIN")
                  .anyRequest()
                  .authenticated();
            })
        // After Nimbus has verified the token, so the blacklist check reuses its claims.
        .addFilterAfter(jwtBlacklistFilter, BearerTokenAuthenticationFilter.class)
        // The default cache opens a session for every 401, so anyone could fill the memory.
        .requestCache(RequestCacheConfigurer::disable)
        .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
        // JSON 401/403 for everyone; without this a browser is redirected to Google instead.
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler)
                    .bearerTokenResolver(bearerTokenResolver())
                    .jwt(
                        jwtConfigurer ->
                            jwtConfigurer
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter())))
        .oauth2Login(
            oauth2 ->
                oauth2
                    .userInfoEndpoint(userInfo -> userInfo.userService(customOAuth2UserService))
                    .successHandler(oauth2LoginSuccessHandler)
                    .failureHandler(oauth2LoginFailureHandler));
    return http.build();
  }

  /**
   * The filter is a bean only so it can be injected above; without this Boot would also register it
   * on the servlet container, running it outside (and before) the security chain.
   */
  @Bean
  public FilterRegistrationBean<JwtBlacklistFilter> jwtBlacklistFilterRegistration(
      JwtBlacklistFilter filter) {
    FilterRegistrationBean<JwtBlacklistFilter> registration = new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  /**
   * Public auth endpoints ignore the Bearer header, so a stale or expired access token cannot turn
   * login, refresh or logout into a 401. Logout reads the header itself.
   */
  @Bean
  public BearerTokenResolver bearerTokenResolver() {
    DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
    RequestMatcher publicAuth = PathPatternRequestMatcher.withDefaults().matcher(PUBLIC_AUTH_PATHS);
    return request -> publicAuth.matches(request) ? null : delegate.resolve(request);
  }

  @Bean
  public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter =
        new JwtGrantedAuthoritiesConverter();
    grantedAuthoritiesConverter.setAuthorityPrefix("ROLE_");
    grantedAuthoritiesConverter.setAuthoritiesClaimName(JwtClaimConstant.ROLES);

    JwtAuthenticationConverter authConverter = new JwtAuthenticationConverter();
    authConverter.setJwtGrantedAuthoritiesConverter(
        jwt -> {
          Collection<GrantedAuthority> authorities =
              new ArrayList<>(grantedAuthoritiesConverter.convert(jwt));

          Optional.ofNullable(jwt.getClaimAsStringList(JwtClaimConstant.PERMISSIONS))
              .ifPresent(
                  permissions ->
                      permissions.forEach(p -> authorities.add(new SimpleGrantedAuthority(p))));

          return authorities;
        });

    return authConverter;
  }
}
