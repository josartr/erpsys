package cl.minimarket.pos.dte.dto;

public record SiiConfigStatusResponse(
        String provider,
        String httpProvider,
        String apiUrl,
        String rutEmisor,
        String razonSocial,
        boolean certificateConfigured,
        String certificateSubject,
        String certificateIssuer,
        String certificateValidUntil,
        boolean certificateValidNow
) {
}
