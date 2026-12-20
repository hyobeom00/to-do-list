package com.asdf.minilog.security.oauth2;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

class HttpCookieOAuth2AuthorizationRequestRepositoryTests {

    private HttpCookieOAuth2AuthorizationRequestRepository repository;

    @BeforeEach
    void setUp() {
        String secret =
                Base64.getEncoder()
                        .encodeToString(
                                "minilog-oauth2-cookie-test-secret-32bytes"
                                        .getBytes(StandardCharsets.UTF_8));
        repository = new HttpCookieOAuth2AuthorizationRequestRepository(new ObjectMapper(), secret);
    }

    private OAuth2AuthorizationRequest sampleRequest() {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("test-client-id")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .scopes(Set.of("profile", "email"))
                .state("random-state-123")
                .attributes(Map.of("registration_id", "google"))
                .build();
    }

    private String extractCookieValue(MockHttpServletResponse response) {
        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).isNotNull();
        String prefix =
                HttpCookieOAuth2AuthorizationRequestRepository
                                .OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME
                        + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        int end = setCookie.indexOf(';', start);
        return end > start ? setCookie.substring(start, end) : setCookie.substring(start);
    }

    @Test
    void testSaveAndLoadAuthorizationRequestRoundTrip() {
        MockHttpServletRequest saveRequest = new MockHttpServletRequest();
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();

        repository.saveAuthorizationRequest(sampleRequest(), saveRequest, saveResponse);

        String setCookieHeader = saveResponse.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookieHeader)
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .contains("Max-Age=180");

        String cookieValue = extractCookieValue(saveResponse);
        MockHttpServletRequest loadRequest = new MockHttpServletRequest();
        loadRequest.setCookies(
                new Cookie(
                        HttpCookieOAuth2AuthorizationRequestRepository
                                .OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                        cookieValue));

        OAuth2AuthorizationRequest loaded = repository.loadAuthorizationRequest(loadRequest);
        assertThat(loaded).isNotNull();
        assertThat(loaded.getClientId()).isEqualTo("test-client-id");
        assertThat(loaded.getState()).isEqualTo("random-state-123");
        assertThat(loaded.getScopes()).containsExactlyInAnyOrder("profile", "email");
        assertThat(loaded.getAttributes()).containsEntry("registration_id", "google");
    }

    @Test
    void testTamperedCookieIsRejected() {
        MockHttpServletRequest saveRequest = new MockHttpServletRequest();
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(sampleRequest(), saveRequest, saveResponse);

        String tampered = extractCookieValue(saveResponse) + "tampered";
        MockHttpServletRequest loadRequest = new MockHttpServletRequest();
        loadRequest.setCookies(
                new Cookie(
                        HttpCookieOAuth2AuthorizationRequestRepository
                                .OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                        tampered));

        assertThat(repository.loadAuthorizationRequest(loadRequest)).isNull();
    }

    @Test
    void testRemoveAuthorizationRequestReturnsRequestAndExpiresCookie() {
        MockHttpServletRequest saveRequest = new MockHttpServletRequest();
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(sampleRequest(), saveRequest, saveResponse);

        MockHttpServletRequest removeRequest = new MockHttpServletRequest();
        removeRequest.setCookies(
                new Cookie(
                        HttpCookieOAuth2AuthorizationRequestRepository
                                .OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                        extractCookieValue(saveResponse)));
        MockHttpServletResponse removeResponse = new MockHttpServletResponse();

        OAuth2AuthorizationRequest removed =
                repository.removeAuthorizationRequest(removeRequest, removeResponse);

        assertThat(removed).isNotNull();
        assertThat(removed.getState()).isEqualTo("random-state-123");
        assertThat(removeResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }
}
