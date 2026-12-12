package cl.minimarket.pos.sales.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class InventoryClient {

    private final RestClient restClient;

    public InventoryClient(@Value("${services.inventory.url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public void deductStock(List<StockItem> items, String bearerToken) {
        Map<String, Object> body = Map.of("items", items);
        restClient.post()
                .uri("/api/products/stock/deduct")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        log.info("Stock descontado correctamente en inventory-service items={}", items.size());
    }

    public void restoreStock(List<StockItem> items, String bearerToken) {
        Map<String, Object> body = Map.of("items", items);
        restClient.post()
                .uri("/api/products/stock/restore")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        log.info("Stock repuesto correctamente en inventory-service items={}", items.size());
    }

    public record StockItem(Long productId, BigDecimal quantity, BigDecimal conversionFactor) {
    }
}
