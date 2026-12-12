package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Adaptador HTTP productivo para integración con SII (Maullin/Palena) o proveedor DTE externo
 * (SimpleAPI / LibreDTE / Haulmer). Se activa configurando SII_PROVIDER=http.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "sii.provider", havingValue = "http")
public class HttpSiiGatewayAdapter implements SiiGatewayAdapter {

    private final SiiProperties properties;

    @Override
    public SiiSubmissionResult submitDte(DteDocument document, String dteXml) {
        RestClient client = RestClient.builder()
                .baseUrl(properties.apiUrl())
                .defaultHeader("Authorization", "Bearer " + properties.apiKey())
                .build();

        Map<?, ?> response = client.post()
                .uri("/dte/emit")
                .contentType(MediaType.APPLICATION_XML)
                .body(dteXml)
                .retrieve()
                .body(Map.class);

        String trackId = response != null && response.get("trackId") != null
                ? String.valueOf(response.get("trackId"))
                : "SII-HTTP-" + document.getFolio();
        log.info("HttpSiiGatewayAdapter envió DTE tipo={} folio={} trackId={}",
                document.getDteType(), document.getFolio(), trackId);
        return new SiiSubmissionResult(trackId, DteStatus.SENT, "Enviado al gateway SII externo");
    }

    @Override
    public SiiStatusResult queryStatus(String trackId) {
        RestClient client = RestClient.builder()
                .baseUrl(properties.apiUrl())
                .defaultHeader("Authorization", "Bearer " + properties.apiKey())
                .build();

        Map<?, ?> response = client.get()
                .uri("/dte/status/{trackId}", trackId)
                .retrieve()
                .body(Map.class);

        String statusStr = response != null && response.get("status") != null
                ? String.valueOf(response.get("status"))
                : "SENT";
        return new SiiStatusResult(DteStatus.valueOf(statusStr), "Estado consultado en SII externo");
    }
}
