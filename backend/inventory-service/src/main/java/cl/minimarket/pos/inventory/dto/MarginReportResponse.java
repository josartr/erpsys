package cl.minimarket.pos.inventory.dto;

import cl.minimarket.pos.inventory.model.UnitType;

import java.math.BigDecimal;
import java.util.List;

public record MarginReportResponse(
        int totalProductsAnalyzed,
        int productsWithXmlCost,
        BigDecimal averageMarginPercent,
        BigDecimal totalEstimatedStockValue,
        BigDecimal totalEstimatedStockCost,
        BigDecimal totalEstimatedGrossProfit,
        List<ProductMarginItem> items
) {
    public record ProductMarginItem(
            Long productId,
            String sku,
            String name,
            UnitType unitType,
            BigDecimal stockQuantity,
            BigDecimal salePrice,
            BigDecimal netSalePrice,
            BigDecimal lastInvoiceCost,
            Long lastInvoiceFolio,
            String lastSupplierName,
            BigDecimal effectiveCost,
            String costSource,
            BigDecimal unitMarginAmount,
            BigDecimal unitMarginPercent,
            BigDecimal netMarginAmount,
            BigDecimal netMarginPercent,
            BigDecimal estimatedStockProfit
    ) {
    }
}
