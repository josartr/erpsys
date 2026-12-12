package cl.minimarket.pos.auth.dto;

import cl.minimarket.pos.auth.model.Role;

import java.time.OffsetDateTime;

public record UserResponse(
        Long id,
        String email,
        String username,
        String fullName,
        Role role,
        Boolean active,
        OffsetDateTime createdAt
) {
}
