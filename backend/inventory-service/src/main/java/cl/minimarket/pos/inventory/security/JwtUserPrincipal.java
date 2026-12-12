package cl.minimarket.pos.inventory.security;

public record JwtUserPrincipal(
        Long userId,
        String email,
        String role
) {
}
