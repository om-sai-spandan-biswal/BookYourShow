package com.projects.BookYourShow.backend.user.repository;

import com.projects.BookYourShow.backend.support.RepositoryTestSupport;
import com.projects.BookYourShow.backend.user.entity.Role;
import com.projects.BookYourShow.backend.user.enums.UserRole;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.junit.jupiter.api.Assertions.*;

class UserRepositoryTest extends RepositoryTestSupport {
    @Autowired UserRepository repository;

    @Test void usersCanShareRolesAndRemovingOneUserDoesNotRemoveSharedRoles() {
        Role userRole = persist(new Role(UserRole.USER));
        Role adminRole = persist(new Role(UserRole.ADMIN));
        var first = user("first@example.com");
        var second = user("second@example.com");
        first.setRoles(Set.of(userRole, adminRole));
        second.setRoles(Set.of(userRole));
        em.flush(); em.clear();

        var savedFirst = repository.findById(first.getId()).orElseThrow();
        var savedSecond = repository.findById(second.getId()).orElseThrow();
        assertEquals(Set.of(UserRole.USER, UserRole.ADMIN), savedFirst.getRoles().stream()
                .map(Role::getName).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of(UserRole.USER), savedSecond.getRoles().stream()
                .map(Role::getName).collect(java.util.stream.Collectors.toSet()));

        repository.delete(savedFirst);
        em.flush(); em.clear();

        assertNotNull(em.find(Role.class, userRole.getId()));
        assertNotNull(em.find(Role.class, adminRole.getId()));
        assertEquals(userRole.getId(), repository.findById(second.getId()).orElseThrow()
                .getRoles().iterator().next().getId());
    }

    @Test void findsExactEmailAndChecksExistence() {
        var user = user("customer@example.com"); em.flush(); em.clear();
        assertEquals(user.getId(),repository.findByEmail("customer@example.com").orElseThrow().getId());
        assertTrue(repository.existsByEmail("customer@example.com"));
        assertTrue(repository.findByEmail("missing@example.com").isEmpty()); assertFalse(repository.existsByEmail("missing@example.com"));
        assertFalse(repository.existsByEmail("CUSTOMER@example.com"));
    }
}
