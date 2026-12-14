package com.projects.BookYourShow.backend.auth.service.impl;

import com.projects.BookYourShow.backend.auth.dto.AuthTokens;
import com.projects.BookYourShow.backend.auth.entity.RefreshToken;
import com.projects.BookYourShow.backend.auth.properties.JwtCookieProperties;
import com.projects.BookYourShow.backend.auth.repository.RefreshTokenRepository;
import com.projects.BookYourShow.backend.auth.security.SecurityUserDetailsService;
import com.projects.BookYourShow.backend.auth.service.JwtService;
import com.projects.BookYourShow.backend.support.RepositoryTestSupport;
import com.projects.BookYourShow.backend.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = "spring.jpa.properties.hibernate.jdbc.batch_size=2")
@Import(RefreshTokenRotationTest.Config.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RefreshTokenRotationTest extends RepositoryTestSupport {
    @Autowired AuthServiceImpl service;
    @Autowired JwtService jwt;
    @Autowired RefreshTokenRepository tokens;
    @Autowired PlatformTransactionManager transactionManager;

    @TestConfiguration
    static class Config {
        @Bean JwtService jwtService() { return mock(JwtService.class); }
        @Bean SecurityUserDetailsService userDetailsService(UserRepository users) { return new SecurityUserDetailsService(users); }
        @Bean AuthServiceImpl authService(SecurityUserDetailsService users, JwtService jwt, RefreshTokenRepository tokens) {
            return new AuthServiceImpl(users, new JwtCookieProperties("refresh", true, true, "Strict"),
                    jwt, null, null, null, null, tokens);
        }
    }

    private record Fixture(String jti, String email, Instant originalExpiry) {}

    @BeforeEach void setupJwt() {
        reset(jwt);
        when(jwt.isRefreshToken(anyString())).thenReturn(true);
        when(jwt.getJtiFromToken(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(jwt.refreshTokenExpiration()).thenReturn(3600L);
        when(jwt.generateAccessToken(any())).thenReturn("access");
        when(jwt.generateRefreshToken(any(), anyString())).thenAnswer(inv -> inv.getArgument(1));
    }

    private Fixture fixture() {
        Fixture fixture = transaction().execute(status -> {
            String jti = UUID.randomUUID().toString();
            String email = UUID.randomUUID() + "@example.com";
            Instant now = Instant.now();
            persist(RefreshToken.builder().jti(jti).user(user(email)).createdAt(now)
                    .expiredAt(now.plusSeconds(600)).revoked(false).build());
            return new Fixture(jti, email, now.plusSeconds(600));
        });
        when(jwt.extractUsername(fixture.jti())).thenReturn(fixture.email());
        return fixture;
    }

    private MockHttpServletRequest request(Fixture fixture) {
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("refresh", fixture.jti()));
        return request;
    }
    private AuthTokens rotate(Fixture fixture) { return service.refreshToken(request(fixture), new MockHttpServletResponse()); }
    private TransactionTemplate transaction() { return new TransactionTemplate(transactionManager); }
    private long tokenCount(Fixture fixture) {
        return transaction().execute(status -> em.createQuery(
                "SELECT COUNT(t) FROM RefreshToken t WHERE t.user.email = :email", Long.class)
                .setParameter("email", fixture.email()).getSingleResult());
    }

    @Test void rotationPersistsRevocationAndExactlyOneSuccessorAndRejectsReplay() {
        Fixture fixture = fixture();
        AuthTokens result = rotate(fixture);
        transaction().executeWithoutResult(status -> {
            RefreshToken original = tokens.findByJti(fixture.jti()).orElseThrow();
            assertTrue(original.getRevoked());
            assertTrue(original.getExpiredAt().isBefore(fixture.originalExpiry()));
            assertEquals(result.refreshToken(), original.getReplacedByJti());
            RefreshToken successor = tokens.findByJti(original.getReplacedByJti()).orElseThrow();
            assertFalse(successor.getRevoked());
            assertEquals(original.getUser().getId(), successor.getUser().getId());
        });
        assertThrows(BadCredentialsException.class, () -> rotate(fixture));
        assertEquals(2, tokenCount(fixture));
    }

    @Test void signingFailureRollsBackRevocationAndInsertedSuccessor() {
        Fixture fixture = fixture();
        when(jwt.generateRefreshToken(any(), anyString())).thenThrow(new IllegalStateException("Signing unavailable"));
        assertThrows(IllegalStateException.class, () -> rotate(fixture));
        assertEquals(1, tokenCount(fixture));
        transaction().executeWithoutResult(status -> {
            RefreshToken original = tokens.findByJti(fixture.jti()).orElseThrow();
            assertFalse(original.getRevoked()); assertNull(original.getReplacedByJti());
            assertEquals(fixture.originalExpiry().getEpochSecond(), original.getExpiredAt().getEpochSecond());
        });
        doAnswer(inv -> inv.getArgument(1)).when(jwt).generateRefreshToken(any(), anyString());
        assertNotNull(rotate(fixture).refreshToken());
    }

    @Test void concurrentReuseWaitsAndOnlyOneRotationSucceeds() throws Exception {
        Fixture fixture = fixture();
        compete(fixture, () -> rotate(fixture));
        assertEquals(2, tokenCount(fixture));
        transaction().executeWithoutResult(status -> assertTrue(tokens.findByJti(fixture.jti()).orElseThrow().getRevoked()));
    }

    @Test void refreshWaitsForLogoutAndCannotRotateRevokedToken() throws Exception {
        Fixture fixture = fixture();
        compete(fixture, () -> service.logout(request(fixture), new MockHttpServletResponse()));
        assertEquals(1, tokenCount(fixture));
        transaction().executeWithoutResult(status -> assertTrue(tokens.findByJti(fixture.jti()).orElseThrow().getRevoked()));
    }

    private void compete(Fixture fixture, Runnable firstAction) throws Exception {
        var firstHasLock = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> first = executor.submit(() -> transaction().executeWithoutResult(status -> {
                firstAction.run();
                firstHasLock.countDown();
                await(releaseFirst);
            }));
            try {
                assertTrue(firstHasLock.await(5, TimeUnit.SECONDS));
                Future<?> second = executor.submit(() -> { secondStarted.countDown(); return rotate(fixture); });
                assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> second.get(300, TimeUnit.MILLISECONDS));
                releaseFirst.countDown();
                first.get(5, TimeUnit.SECONDS);
                ExecutionException failure = assertThrows(ExecutionException.class, () -> second.get(5, TimeUnit.SECONDS));
                assertInstanceOf(BadCredentialsException.class, failure.getCause());
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Transaction coordination timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt(); throw new AssertionError(exception);
        }
    }
}
