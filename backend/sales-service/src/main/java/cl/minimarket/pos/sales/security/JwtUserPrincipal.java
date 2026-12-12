package cl.minimarket.pos.sales.security;

public record JwtUserPrincipal(
        Long userId,
        String email,
        String role,
        String rawToken
) {
}
