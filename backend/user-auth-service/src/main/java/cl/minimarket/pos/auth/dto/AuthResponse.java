package cl.minimarket.pos.auth.dto;

import cl.minimarket.pos.auth.model.Role;

public record AuthResponse(
        String token,
        Long userId,
        String email,
        String username,
        String fullName,
        Role role
) {
}
