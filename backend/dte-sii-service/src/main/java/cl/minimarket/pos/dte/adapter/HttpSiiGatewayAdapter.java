package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Adaptador HTTP productivo para envío de DTE al SII de Chile vía proveedor externo
 * (SimpleAPI, LibreDTE, Haulmer) o gateway SII propio (Maullin/Palena).
 *
 * Activación:
 *   SII_PROVIDER=http
 *   SII_HTTP_PROVIDER=simpleapi | libredte | haulmer | generic
 *   SII_API_URL=https://...
 *   SII_API_KEY=...
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "sii.provider", havingValue = "http")
public class HttpSiiGatewayAdapter implements SiiGatewayAdapter {

    private final SiiProperties properties;
    private final RestClient.Builder restClientBuilder;

    @Autowired
    public HttpSiiGatewayAdapter(SiiProperties properties) {
        this(properties, RestClient.builder());
    }

    public HttpSiiGatewayAdapter(SiiProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public SiiSubmissionResult submitDte(DteDocument document, String dteXml) {
        String payloadXml = (document.getEnvioDteXml() != null && !document.getEnvioDteXml().isBlank())
                ? document.getEnvioDteXml()
                : dteXml;

        String profile = properties.resolvedHttpProvider();
        return switch (profile) {
            case "simpleapi" -> submitViaSimpleApi(document, payloadXml);
            case "libredte" -> submitViaLibreDte(document, payloadXml);
            case "haulmer" -> submitViaHaulmer(document, payloadXml);
            default -> submitViaGeneric(document, payloadXml);
        };
    }

    @Override
    public SiiStatusResult queryStatus(String trackId) {
        String profile = properties.resolvedHttpProvider();
        return switch (profile) {
            case "simpleapi" -> querySimpleApi(trackId);
            case "libredte" -> queryLibreDte(trackId);
            case "haulmer" -> queryHaulmer(trackId);
            default -> queryGeneric(trackId);
        };
    }

    private SiiSubmissionResult submitViaSimpleApi(DteDocument doc, String xml) {
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, properties.apiKey());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rutEmisor", doc.getRutEmisor());
        body.put("tipoDte", doc.getDteType());
        body.put("folio", doc.getFolio());
        body.put("xml", Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.ISO_8859_1)));

        Map<?, ?> response = client.post()
                .uri("/api/v1/dte/envio")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
        return parseSubmission("simpleapi", doc, response);
    }

    private SiiSubmissionResult submitViaLibreDte(DteDocument doc, String xml) {
        String basic = Base64.getEncoder().encodeToString((properties.apiKey() + ":X").getBytes(StandardCharsets.UTF_8));
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("emisor", doc.getRutEmisor());
        body.put("dte", doc.getDteType());
        body.put("folio", doc.getFolio());
        body.put("xml", Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.ISO_8859_1)));

        Map<?, ?> response = client.post()
                .uri("/dte/documentos/emitir")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
        return parseSubmission("libredte", doc, response);
    }

    private SiiSubmissionResult submitViaHaulmer(DteDocument doc, String xml) {
        RestClient client = buildClient("apikey", properties.apiKey());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("response", new String[]{"XML", "FOLIO", "TIMBRE"});
        body.put("dteXml", xml);

        Map<?, ?> response = client.post()
                .uri("/document")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
        return parseSubmission("haulmer", doc, response);
    }

    private SiiSubmissionResult submitViaGeneric(DteDocument doc, String xml) {
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey());
        Map<?, ?> response = client.post()
                .uri("/dte/emit")
                .contentType(MediaType.APPLICATION_XML)
                .body(xml)
                .retrieve()
                .body(Map.class);
        return parseSubmission("generic", doc, response);
    }

    private SiiStatusResult querySimpleApi(String trackId) {
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, properties.apiKey());
        Map<?, ?> response = client.get()
                .uri("/api/v1/dte/consulta/{trackId}", trackId)
                .retrieve()
                .body(Map.class);
        return parseStatus("simpleapi", response);
    }

    private SiiStatusResult queryLibreDte(String trackId) {
        String basic = Base64.getEncoder().encodeToString((properties.apiKey() + ":X").getBytes(StandardCharsets.UTF_8));
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, "Basic " + basic);
        Map<?, ?> response = client.get()
                .uri("/dte/dte_emitidos/consultar/{trackId}", trackId)
                .retrieve()
                .body(Map.class);
        return parseStatus("libredte", response);
    }

    private SiiStatusResult queryHaulmer(String trackId) {
        RestClient client = buildClient("apikey", properties.apiKey());
        Map<?, ?> response = client.get()
                .uri("/document/{trackId}", trackId)
                .retrieve()
                .body(Map.class);
        return parseStatus("haulmer", response);
    }

    private SiiStatusResult queryGeneric(String trackId) {
        RestClient client = buildClient(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey());
        Map<?, ?> response = client.get()
                .uri("/dte/status/{trackId}", trackId)
                .retrieve()
                .body(Map.class);
        return parseStatus("generic", response);
    }

    private RestClient buildClient(String authHeaderName, String authHeaderValue) {
        RestClient.Builder builder = restClientBuilder.clone().baseUrl(properties.apiUrl());
        if (authHeaderValue != null && !authHeaderValue.isBlank()) {
            builder.defaultHeader(authHeaderName, authHeaderValue);
        }
        return builder.build();
    }

    private SiiSubmissionResult parseSubmission(String profile, DteDocument doc, Map<?, ?> response) {
        String trackId = extractFirst(response, "trackId", "track_id", "TRACKID", "token", "id");
        if (trackId == null || trackId.isBlank()) {
            trackId = "SII-" + profile.toUpperCase() + "-" + doc.getDteType() + "-" + doc.getFolio();
        }
        String rawStatus = extractFirst(response, "status", "estado", "ESTADO");
        DteStatus status = mapStatus(rawStatus, DteStatus.SENT);
        String glosa = extractFirst(response, "glosa", "message", "descripcion");
        if (glosa == null || glosa.isBlank()) {
            glosa = "Enviado vía proveedor DTE (" + profile + ")";
        }
        log.info("HttpSiiGatewayAdapter[{}] envió DTE tipo={} folio={} trackId={} status={}",
                profile, doc.getDteType(), doc.getFolio(), trackId, status);
        return new SiiSubmissionResult(trackId, status, glosa);
    }

    private SiiStatusResult parseStatus(String profile, Map<?, ?> response) {
        String rawStatus = extractFirst(response, "status", "estado", "ESTADO");
        DteStatus status = mapStatus(rawStatus, DteStatus.SENT);
        String glosa = extractFirst(response, "glosa", "message", "descripcion");
        if (glosa == null || glosa.isBlank()) {
            glosa = "Estado consultado en proveedor DTE (" + profile + ")";
        }
        return new SiiStatusResult(status, glosa);
    }

    private String extractFirst(Map<?, ?> map, String... keys) {
        if (map == null) return null;
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return null;
    }

    DteStatus mapStatus(String raw, DteStatus fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String upper = raw.trim().toUpperCase();
        return switch (upper) {
            case "ACCEPTED", "ACEPTADO", "EPR", "DOK", "OK" -> DteStatus.ACCEPTED;
            case "REJECTED", "RECHAZADO", "RCH", "RCT", "ERROR" -> DteStatus.REJECTED;
            case "SENT", "ENVIADO", "SOK", "PROCESANDO" -> DteStatus.SENT;
            case "PENDING", "PENDIENTE" -> DteStatus.PENDING;
            default -> fallback;
        };
    }
}
