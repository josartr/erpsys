package cl.minimarket.pos.bff.service;

import cl.minimarket.pos.bff.client.DownstreamClient;
import cl.minimarket.pos.bff.dto.DashboardResponse;
import cl.minimarket.pos.bff.dto.InventorySummaryResponse;
import cl.minimarket.pos.bff.dto.ProductDto;
import cl.minimarket.pos.bff.dto.UserProfileDto;
import cl.minimarket.pos.bff.security.JwtUserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BffServiceTest {

    @Mock
    private DownstreamClient downstreamClient;

    @InjectMocks
    private BffService bffService;

    private ProductDto sampleUnitProduct() {
        return new ProductDto(
                1L, "BEB-COLA-350", null, "Bebida Cola 350ml", "UNIT",
                "7801610001011", "Unidad", BigDecimal.ONE,
                new BigDecimal("1000.00"), new BigDecimal("1000.00"), new BigDecimal("10.000")
        );
    }

    private ProductDto sampleWeightProduct() {
        return new ProductDto(
                2L, "PAN-MARRAQ-KG", "101", "Pan Marraqueta", "WEIGHT",
                "101", "Granel (Kg)", BigDecimal.ONE,
                new BigDecimal("2000.00"), new BigDecimal("2000.00"), new BigDecimal("5.500")
        );
    }

    @Test
    void getDashboard_includesLowStockAlertsForAdmin() {
        JwtUserPrincipal admin = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "tok");
        UserProfileDto profile = new UserProfileDto(1L, "admin@minimarket.cl", "admin", "Admin", "ADMIN", true);

        when(downstreamClient.getUserProfile(1L, "tok")).thenReturn(profile);
        when(downstreamClient.getAvailableProducts("tok")).thenReturn(List.of(sampleUnitProduct()));
        when(downstreamClient.getLowStockProducts("tok")).thenReturn(List.of(sampleWeightProduct()));

        DashboardResponse dashboard = bffService.getDashboard(admin);

        assertThat(dashboard.profile().email()).isEqualTo("admin@minimarket.cl");
        assertThat(dashboard.availableProducts()).hasSize(1);
        assertThat(dashboard.lowStockAlerts()).hasSize(1);
        assertThat(dashboard.totalAvailableCount()).isEqualTo(1);
    }

    @Test
    void getDashboard_skipsLowStockAlertsForCashier() {
        JwtUserPrincipal cashier = new JwtUserPrincipal(2L, "cajero1@minimarket.cl", "CASHIER", "tok2");
        UserProfileDto profile = new UserProfileDto(2L, "cajero1@minimarket.cl", "cajero1", "Cajero", "CASHIER", true);

        when(downstreamClient.getUserProfile(2L, "tok2")).thenReturn(profile);
        when(downstreamClient.getAvailableProducts("tok2")).thenReturn(List.of(sampleUnitProduct()));

        DashboardResponse dashboard = bffService.getDashboard(cashier);

        assertThat(dashboard.lowStockAlerts()).isEmpty();
        verify(downstreamClient, never()).getLowStockProducts("tok2");
    }

    @Test
    void getInventorySummary_calculatesAggregatedTotals() {
        JwtUserPrincipal principal = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "tok");
        when(downstreamClient.getAvailableProducts("tok"))
                .thenReturn(List.of(sampleUnitProduct(), sampleWeightProduct()));

        InventorySummaryResponse summary = bffService.getInventorySummary(principal);

        assertThat(summary.totalAvailableProducts()).isEqualTo(2);
        assertThat(summary.unitProductsCount()).isEqualTo(1);
        assertThat(summary.weightProductsCount()).isEqualTo(1);
        assertThat(summary.totalStockUnits()).isEqualByComparingTo("15.500");
        // 10 * 1000 + 5.5 * 2000 = 21000.00
        assertThat(summary.estimatedInventoryValue()).isEqualByComparingTo("21000.00");
    }

    @Test
    void getErpOverview_includesExpiringBatchesAndCafFolios() {
        JwtUserPrincipal admin = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "tok");
        UserProfileDto profile = new UserProfileDto(1L, "admin@minimarket.cl", "admin", "Admin", "ADMIN", true);

        when(downstreamClient.getUserProfile(1L, "tok")).thenReturn(profile);
        when(downstreamClient.getAvailableProducts("tok")).thenReturn(List.of(sampleUnitProduct()));
        when(downstreamClient.getLowStockProducts("tok")).thenReturn(List.of());
        when(downstreamClient.getExpiringBatches("tok", 30))
                .thenReturn(List.of(java.util.Map.of("batchNumber", "LOTE-A", "daysUntilExpiration", 5)));
        when(downstreamClient.getDailySalesSummary("tok"))
                .thenReturn(java.util.Map.of("salesCount", 3, "totalGross", 15000));
        when(downstreamClient.getCafFolios("tok"))
                .thenReturn(List.of(java.util.Map.of("dteType", 39, "remainingFolios", 4999)));

        var overview = bffService.getErpOverview(admin);

        assertThat(overview.expiringBatches()).hasSize(1);
        assertThat(overview.cafFolios()).hasSize(1);
        assertThat(overview.dailySalesSummary()).containsEntry("salesCount", 3);
    }
}
