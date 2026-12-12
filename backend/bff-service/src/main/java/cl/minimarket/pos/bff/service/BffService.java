package cl.minimarket.pos.bff.service;

import cl.minimarket.pos.bff.client.DownstreamClient;
import cl.minimarket.pos.bff.dto.DashboardResponse;
import cl.minimarket.pos.bff.dto.ErpOverviewResponse;
import cl.minimarket.pos.bff.dto.InventorySummaryResponse;
import cl.minimarket.pos.bff.dto.ProductDto;
import cl.minimarket.pos.bff.dto.UserProfileDto;
import cl.minimarket.pos.bff.security.JwtUserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class BffService {

    private final DownstreamClient downstreamClient;

    public DashboardResponse getDashboard(JwtUserPrincipal principal) {
        UserProfileDto profile = downstreamClient.getUserProfile(principal.userId(), principal.rawToken());
        List<ProductDto> available = downstreamClient.getAvailableProducts(principal.rawToken());
        List<ProductDto> lowStock = "ADMIN".equalsIgnoreCase(principal.role())
                ? downstreamClient.getLowStockProducts(principal.rawToken())
                : List.of();

        log.info("Dashboard BFF generado userId={} role={} available={} lowStock={}",
                principal.userId(), principal.role(), available.size(), lowStock.size());

        return new DashboardResponse(profile, available, lowStock, available.size());
    }

    public ErpOverviewResponse getErpOverview(JwtUserPrincipal principal) {
        String token = principal.rawToken();
        UserProfileDto profile = downstreamClient.getUserProfile(principal.userId(), token);
        InventorySummaryResponse inventorySummary = getInventorySummary(principal);
        List<ProductDto> lowStock = downstreamClient.getLowStockProducts(token);
        List<Map<String, Object>> expiringBatches = downstreamClient.getExpiringBatches(token, 30);
        Map<String, Object> dailySales = downstreamClient.getDailySalesSummary(token);
        List<Map<String, Object>> cafFolios = downstreamClient.getCafFolios(token);

        log.info("ERP Overview BFF generado userId={} lowStock={} expiringBatches={} cafRanges={}",
                principal.userId(), lowStock.size(),
                expiringBatches != null ? expiringBatches.size() : 0,
                cafFolios != null ? cafFolios.size() : 0);

        return new ErpOverviewResponse(profile, inventorySummary, lowStock, expiringBatches, dailySales, cafFolios);
    }

    public List<ProductDto> getAvailableProducts(JwtUserPrincipal principal) {
        return downstreamClient.getAvailableProducts(principal.rawToken());
    }

    public List<ProductDto> getAllProducts(JwtUserPrincipal principal) {
        return downstreamClient.getAllProducts(principal.rawToken());
    }

    public ProductDto scanProduct(String code, JwtUserPrincipal principal) {
        return downstreamClient.scanProduct(code, principal.rawToken());
    }

    public InventorySummaryResponse getInventorySummary(JwtUserPrincipal principal) {
        List<ProductDto> available = downstreamClient.getAvailableProducts(principal.rawToken());

        int unitCount = 0;
        int weightCount = 0;
        BigDecimal totalStock = BigDecimal.ZERO;
        BigDecimal totalValue = BigDecimal.ZERO;

        for (ProductDto product : available) {
            if ("WEIGHT".equalsIgnoreCase(product.unitType())) {
                weightCount++;
            } else {
                unitCount++;
            }
            BigDecimal stock = product.stockQuantity() != null ? product.stockQuantity() : BigDecimal.ZERO;
            BigDecimal price = product.unitSalePrice() != null ? product.unitSalePrice() : BigDecimal.ZERO;
            totalStock = totalStock.add(stock);
            totalValue = totalValue.add(stock.multiply(price));
        }

        return new InventorySummaryResponse(
                principal.userId(),
                available.size(),
                unitCount,
                weightCount,
                totalStock.setScale(3, RoundingMode.HALF_UP),
                totalValue.setScale(2, RoundingMode.HALF_UP)
        );
    }
}
