package cl.minimarket.pos.auth.security;

public record JwtUserPrincipal(
        Long userId,
        String email,
        String role
) {
}
