package cl.minimarket.pos.dte.adapter;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sii")
public record SiiProperties(
        String provider,
        String rutEmisor,
        String razonSocial,
        String giro,
        String acteco,
        String dirOrigen,
        String cmnaOrigen,
        String apiUrl,
        String apiKey
) {
}
