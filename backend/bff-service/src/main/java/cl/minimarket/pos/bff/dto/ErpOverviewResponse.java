package cl.minimarket.pos.bff.dto;

import java.util.List;
import java.util.Map;

public record ErpOverviewResponse(
        UserProfileDto profile,
        InventorySummaryResponse inventorySummary,
        List<ProductDto> lowStockAlerts,
        List<Map<String, Object>> expiringBatches,
        Map<String, Object> dailySalesSummary,
        List<Map<String, Object>> cafFolios
) {
    public ErpOverviewResponse(
            UserProfileDto profile,
            InventorySummaryResponse inventorySummary,
            List<ProductDto> lowStockAlerts,
            Map<String, Object> dailySalesSummary,
            List<Map<String, Object>> cafFolios
    ) {
        this(profile, inventorySummary, lowStockAlerts, List.of(), dailySalesSummary, cafFolios);
    }
}
