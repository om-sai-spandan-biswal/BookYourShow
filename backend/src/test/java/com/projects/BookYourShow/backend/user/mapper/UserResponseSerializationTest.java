package com.projects.BookYourShow.backend.user.mapper;

import com.projects.BookYourShow.backend.shared.advice.ApiResponse;
import com.projects.BookYourShow.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

class UserResponseSerializationTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void mappedUserResponseDoesNotExposePasswordHash() {
        User user = new User();
        user.setName("Customer");
        user.setEmail("customer@example.com");
        user.setPassword("sensitive-password-hash");
        user.setEnabled(true);

        var response = Mappers.getMapper(UserMapper.class).toResponse(user);
        var json = mapper.valueToTree(new ApiResponse<>(response));
        assertEquals("customer@example.com", json.path("data").path("email").asString());
        assertFalse(json.path("data").has("password"));
        assertFalse(json.toString().contains(user.getPassword()));
    }

    @Test
    void entitySerializationAlsoExcludesPassword() {
        User user = new User();
        user.setPassword("sensitive-password-hash");
        var json = mapper.valueToTree(user);
        assertFalse(json.has("password"));
        assertFalse(json.toString().contains(user.getPassword()));
    }
}
