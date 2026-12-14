package com.projects.BookYourShow.backend.auth.repository;

import com.projects.BookYourShow.backend.support.RepositoryTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.junit.jupiter.api.Assertions.*;
import com.projects.BookYourShow.backend.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import java.time.Instant;

class RefreshTokenRepositoryTest extends RepositoryTestSupport {
    @Autowired RefreshTokenRepository repository;

    @Test void lockingLookupReturnsRevokedTokenWithWriteLockForReplayValidation() {
        var now = Instant.now();
        var token = persist(RefreshToken.builder().user(user("locked@example.com")).jti("locked-jti")
                .createdAt(now).expiredAt(now.plusSeconds(600)).revoked(true).build());
        em.flush(); em.clear();

        var locked = repository.findByJtiForUpdate("locked-jti").orElseThrow();

        assertEquals(token.getId(), locked.getId());
        assertTrue(locked.getRevoked());
        assertEquals(LockModeType.PESSIMISTIC_WRITE, em.getLockMode(locked));
        assertTrue(repository.findByJtiForUpdate("missing-jti").isEmpty());
    }

    @Test void duplicateJtisAreRejectedByDatabase() {
        var now = Instant.now();
        var user = user("unique@example.com");
        persist(RefreshToken.builder().user(user).jti("duplicate-jti").createdAt(now)
                .expiredAt(now.plusSeconds(600)).revoked(false).build());
        em.flush();

        assertThrows(PersistenceException.class, () -> {
            persist(RefreshToken.builder().user(user).jti("duplicate-jti").createdAt(now)
                    .expiredAt(now.plusSeconds(600)).revoked(false).build());
            em.flush();
        });
    }

    @Test void findsExactJtiAndReturnsEmptyForMissingToken() {
        var user = user("customer@example.com"); var now = java.time.Instant.now();
        var token = persist(com.projects.BookYourShow.backend.auth.entity.RefreshToken.builder().user(user).jti("token-id")
            .createdAt(now).expiredAt(now.plusSeconds(3600)).revoked(false).build());
        em.flush(); em.clear();
        assertEquals(token.getId(),repository.findByJti("token-id").orElseThrow().getId());
        assertTrue(repository.findByJti("missing-id").isEmpty());
    }
}
