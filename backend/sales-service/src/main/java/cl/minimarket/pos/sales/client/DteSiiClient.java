package cl.minimarket.pos.sales.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
public class DteSiiClient {

    private final RestClient restClient;

    public DteSiiClient(@Value("${services.dte-sii.url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public DteEmissionResult emitDte(EmitPayload payload, String bearerToken) {
        DteEmissionResult result = restClient.post()
                .uri("/api/dte/emit")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(DteEmissionResult.class);
        if (result != null) {
            log.info("DTE emitido vía dte-sii-service tipo={} folio={} status={}",
                    result.dteType(), result.folio(), result.siiStatus());
        }
        return result;
    }

    public record EmitPayload(
            Long saleId,
            Integer dteType,
            String rutReceptor,
            String razonSocialReceptor,
            BigDecimal montoNeto,
            BigDecimal montoIva,
            BigDecimal montoTotal,
            List<Line> items,
            Integer refDteType,
            Long refFolio,
            LocalDate refDate,
            Integer refCodRef,
            String refReason
    ) {
        public EmitPayload(
                Long saleId,
                Integer dteType,
                String rutReceptor,
                String razonSocialReceptor,
                BigDecimal montoNeto,
                BigDecimal montoIva,
                BigDecimal montoTotal,
                List<Line> items
        ) {
            this(saleId, dteType, rutReceptor, razonSocialReceptor, montoNeto, montoIva, montoTotal, items,
                    null, null, null, null, null);
        }

        public record Line(String name, BigDecimal quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DteEmissionResult(
            Long id,
            Integer dteType,
            Long folio,
            String siiTrackId,
            String siiStatus
    ) {
    }
}
