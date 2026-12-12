package cl.minimarket.pos.dte.security;

public record JwtUserPrincipal(
        Long userId,
        String email,
        String role
) {
}
