package cl.minimarket.pos.bff.security;

public record JwtUserPrincipal(
        Long userId,
        String email,
        String role,
        String rawToken
) {
}
