package cl.minimarket.pos.bff.dto;

import java.util.List;

public record DashboardResponse(
        UserProfileDto profile,
        List<ProductDto> availableProducts,
        List<ProductDto> lowStockAlerts,
        int totalAvailableCount
) {
}
