package com.eventticketing.bookingservice.security;

import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationFilterTest {

    private SecretKey key;
    private JwtAuthenticationFilter filter;
    private final String userId = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        key = Jwts.SIG.HS256.key().build();

        String secret = Base64.getEncoder()
                .encodeToString(key.getEncoded());

        filter = new JwtAuthenticationFilter(
                new JwtProvider(secret)
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAuthenticateValidToken() throws Exception {
        Authentication authentication = authenticate(
                "Bearer " + token(key, Instant.now().plusSeconds(300))
        );

        assertNotNull(authentication);
        assertTrue(authentication.isAuthenticated());
        assertEquals(userId, authentication.getName());

        assertEquals(
                List.of("ROLE_USER"),
                authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .toList()
        );
    }

    @Test
    void shouldIgnoreMissingAuthorizationHeader() throws Exception {
        assertNull(authenticate(null));
    }

    @Test
    void shouldIgnoreInvalidAuthorizationHeader() throws Exception {
        assertNull(authenticate("Basic invalid"));
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        assertNull(authenticate(
                "Bearer " + token(key, Instant.now().minusSeconds(60))
        ));
    }

    @Test
    void shouldRejectInvalidSignature() throws Exception {
        SecretKey differentKey = Jwts.SIG.HS256.key().build();

        assertNull(authenticate(
                "Bearer " + token(
                        differentKey,
                        Instant.now().plusSeconds(300)
                )
        ));
    }

    @Test
    void shouldRejectMalformedToken() throws Exception {
        assertNull(authenticate("Bearer invalid-token"));
    }

    @Test
    void shouldRejectEmptyToken() throws Exception {
        assertNull(authenticate("Bearer "));
    }

    @Test
    void shouldNotAuthenticateUsingCookie() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        request.setCookies(new Cookie(
                "jwt",
                token(key, Instant.now().plusSeconds(300))
        ));

        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                chain
        );

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertSame(request, chain.getRequest());
    }

    private Authentication authenticate(String header) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();

        if (header != null) {
            request.addHeader("Authorization", header);
        }

        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                chain
        );

        assertSame(request, chain.getRequest());

        return SecurityContextHolder.getContext()
                .getAuthentication();
    }

    private String token(SecretKey signingKey, Instant expiration) {
        return Jwts.builder()
                .subject(userId)
                .claim("roles", List.of("ROLE_USER"))
                .expiration(Date.from(expiration))
                .signWith(signingKey)
                .compact();
    }
}