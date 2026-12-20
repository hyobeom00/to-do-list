package com.asdf.minilog.config;

import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtRequestFilter;
import com.asdf.minilog.security.oauth2.CustomOAuth2UserService;
import com.asdf.minilog.security.oauth2.HttpCookieOAuth2AuthorizationRequestRepository;
import com.asdf.minilog.security.oauth2.OAuth2AuthenticationFailureHandler;
import com.asdf.minilog.security.oauth2.OAuth2AuthenticationSuccessHandler;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtRequestFilter jwtRequestFilter;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider;
    private final ObjectProvider<CustomOAuth2UserService> customOAuth2UserServiceProvider;
    private final ObjectProvider<OAuth2AuthenticationSuccessHandler> oAuth2SuccessHandlerProvider;
    private final ObjectProvider<OAuth2AuthenticationFailureHandler> oAuth2FailureHandlerProvider;
    private final ObjectProvider<HttpCookieOAuth2AuthorizationRequestRepository>
            oAuth2AuthorizationRequestRepositoryProvider;

    @Value("${spring.graphql.graphiql.path}")
    private String graphiqlPath;

    @Value("${spring.graphql.graphiql.enabled:false}")
    private boolean graphiqlEnabled;

    @Value("${springdoc.swagger-ui.enabled:true}")
    private boolean swaggerUiEnabled;

    @Value("${app.cors.allowed-origins:http://localhost:3000}")
    private String allowedOrigins;

    @Autowired
    public SecurityConfig(
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            JwtRequestFilter jwtRequestFilter,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider,
            ObjectProvider<CustomOAuth2UserService> customOAuth2UserServiceProvider,
            ObjectProvider<OAuth2AuthenticationSuccessHandler> oAuth2SuccessHandlerProvider,
            ObjectProvider<OAuth2AuthenticationFailureHandler> oAuth2FailureHandlerProvider,
            ObjectProvider<HttpCookieOAuth2AuthorizationRequestRepository>
                    oAuth2AuthorizationRequestRepositoryProvider) {
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.jwtRequestFilter = jwtRequestFilter;
        this.clientRegistrationRepositoryProvider = clientRegistrationRepositoryProvider;
        this.customOAuth2UserServiceProvider = customOAuth2UserServiceProvider;
        this.oAuth2SuccessHandlerProvider = oAuth2SuccessHandlerProvider;
        this.oAuth2FailureHandlerProvider = oAuth2FailureHandlerProvider;
        this.oAuth2AuthorizationRequestRepositoryProvider =
                oAuth2AuthorizationRequestRepositoryProvider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins =
                Arrays.stream(allowedOrigins.split(","))
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(
                        (request) -> {
                            // 헬스체크, 로그인, 토큰 재발급, OAuth2 인가/콜백, 회원가입(POST /api/v2/user)은 미인증 요청 허용
                            request.requestMatchers(
                                            "/actuator/health",
                                            "/api/v2/auth/login",
                                            "/api/v2/auth/refresh",
                                            "/oauth2/**",
                                            "/login/oauth2/**")
                                    .permitAll()
                                    .requestMatchers(HttpMethod.POST, "/api/v2/user")
                                    .permitAll()
                                    .requestMatchers(HttpMethod.DELETE, "/api/v2/user/{userId}")
                                    .hasRole("ADMIN");
                            // Swagger UI 및 GraphiQL은 프로파일에서 활성화된 경우에만 공개 (prod 프로파일에서는 차단)
                            if (swaggerUiEnabled) {
                                request.requestMatchers("/swagger-ui/**", "/v3/api-docs/**")
                                        .permitAll();
                            }
                            if (graphiqlEnabled) {
                                request.requestMatchers("/" + graphiqlPath).permitAll();
                            }
                            request.anyRequest().authenticated();
                        })
                .exceptionHandling(
                        exceptionHandling ->
                                exceptionHandling.authenticationEntryPoint(
                                        jwtAuthenticationEntryPoint))
                // OAuth2 인가 요청은 HttpOnly 쿠키 기반 저장소에 보관하므로 서버 세션 없이 완전 STATELESS 유지
                .sessionManagement(
                        sessionManagement ->
                                sessionManagement.sessionCreationPolicy(
                                        SessionCreationPolicy.STATELESS));

        // OAuth2 클라이언트 빈이 등록된 런타임/통합 테스트 환경에서만 oauth2Login 활성화
        // (@WebMvcTest 슬라이스 테스트에서는 기존 컨트롤러 테스트에 불필요한 OAuth2 빈 의존을 강제하지 않음)
        if (clientRegistrationRepositoryProvider.getIfAvailable() != null
                && customOAuth2UserServiceProvider.getIfAvailable() != null
                && oAuth2SuccessHandlerProvider.getIfAvailable() != null
                && oAuth2FailureHandlerProvider.getIfAvailable() != null
                && oAuth2AuthorizationRequestRepositoryProvider.getIfAvailable() != null) {
            httpSecurity.oauth2Login(
                    oauth2 ->
                            oauth2.authorizationEndpoint(
                                            authorization ->
                                                    authorization.authorizationRequestRepository(
                                                            oAuth2AuthorizationRequestRepositoryProvider
                                                                    .getObject()))
                                    .userInfoEndpoint(
                                            userInfo ->
                                                    userInfo.userService(
                                                            customOAuth2UserServiceProvider
                                                                    .getObject()))
                                    .successHandler(oAuth2SuccessHandlerProvider.getObject())
                                    .failureHandler(oAuth2FailureHandlerProvider.getObject()));
        }

        httpSecurity.addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);
        return httpSecurity.build();
    }
}
