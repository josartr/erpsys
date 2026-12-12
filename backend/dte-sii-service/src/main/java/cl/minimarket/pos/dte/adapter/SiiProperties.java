package cl.minimarket.pos.dte.adapter;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "sii")
public record SiiProperties(
        String provider,
        String httpProvider,
        String rutEmisor,
        String razonSocial,
        String giro,
        String acteco,
        String dirOrigen,
        String cmnaOrigen,
        String apiUrl,
        String apiKey,
        String certPath,
        String certPassword,
        String certAlias,
        String rutEnvia,
        String fchResol,
        Integer nroResol
) {
    @ConstructorBinding
    public SiiProperties {
    }
    /**
     * Constructor retrocompatible usado en pruebas unitarias sin certificado digital ni broker externo.
     */
    public SiiProperties(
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
        this(provider, "generic", rutEmisor, razonSocial, giro, acteco, dirOrigen, cmnaOrigen,
                apiUrl, apiKey, "", "", "", rutEmisor, "2026-01-01", 0);
    }

    public String resolvedHttpProvider() {
        return (httpProvider != null && !httpProvider.isBlank()) ? httpProvider.trim().toLowerCase() : "generic";
    }

    public boolean hasCertificateConfigured() {
        return certPath != null && !certPath.isBlank();
    }
}
