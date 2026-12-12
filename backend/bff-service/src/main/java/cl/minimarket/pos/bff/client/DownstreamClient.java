package cl.minimarket.pos.bff.client;

import cl.minimarket.pos.bff.dto.ProductDto;
import cl.minimarket.pos.bff.dto.UserProfileDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class DownstreamClient {

    private final WebClient userAuthWebClient;
    private final WebClient inventoryWebClient;
    private final WebClient salesWebClient;
    private final WebClient dteSiiWebClient;
    private final ObjectMapper objectMapper;

    public DownstreamClient(
            @Qualifier("userAuthWebClient") WebClient userAuthWebClient,
            @Qualifier("inventoryWebClient") WebClient inventoryWebClient,
            @Qualifier("salesWebClient") WebClient salesWebClient,
            @Qualifier("dteSiiWebClient") WebClient dteSiiWebClient,
            ObjectMapper objectMapper
    ) {
        this.userAuthWebClient = userAuthWebClient;
        this.inventoryWebClient = inventoryWebClient;
        this.salesWebClient = salesWebClient;
        this.dteSiiWebClient = dteSiiWebClient;
        this.objectMapper = objectMapper;
    }

    public UserProfileDto getUserProfile(Long userId, String token) {
        return userAuthWebClient.get()
                .uri("/api/users/{id}", userId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(UserProfileDto.class)
                .block();
    }

    public List<ProductDto> getAvailableProducts(String token) {
        JsonNode root = inventoryWebClient.get()
                .uri("/api/products/available")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();
        return extractProductList(root);
    }

    public List<ProductDto> getAllProducts(String token) {
        JsonNode root = inventoryWebClient.get()
                .uri("/api/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();
        return extractProductList(root);
    }

    public List<ProductDto> getLowStockProducts(String token) {
        JsonNode root = inventoryWebClient.get()
                .uri("/api/products/low-stock")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block();
        return extractProductList(root);
    }

    public ProductDto scanProduct(String code, String token) {
        return inventoryWebClient.get()
                .uri("/api/products/scan/{code}", code)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(ProductDto.class)
                .block();
    }

    public Map<String, Object> getDailySalesSummary(String token) {
        return salesWebClient.get()
                .uri("/api/sales/summary/daily")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .block();
    }

    public List<Map<String, Object>> getCafFolios(String token) {
        return dteSiiWebClient.get()
                .uri("/api/dte/caf")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
    }

    public List<Map<String, Object>> getExpiringBatches(String token, int days) {
        List<Map<String, Object>> result = inventoryWebClient.get()
                .uri(uriBuilder -> uriBuilder.path("/api/inventory/batches/expiring").queryParam("days", days).build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                .block();
        return result != null ? result : List.of();
    }

    private List<ProductDto> extractProductList(JsonNode root) {
        if (root == null || root.isNull()) {
            return List.of();
        }
        JsonNode arrayNode = null;
        if (root.isArray()) {
            arrayNode = root;
        } else if (root.has("_embedded") && root.get("_embedded").isObject()) {
            Iterator<JsonNode> elements = root.get("_embedded").elements();
            if (elements.hasNext()) {
                arrayNode = elements.next();
            }
        } else if (root.has("content") && root.get("content").isArray()) {
            arrayNode = root.get("content");
        }

        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }

        List<ProductDto> result = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            result.add(objectMapper.convertValue(item, ProductDto.class));
        }
        return result;
    }
}
