package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.MarginReportResponse;
import cl.minimarket.pos.inventory.dto.SupplierSummaryResponse;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.SupplierInvoice;
import cl.minimarket.pos.inventory.model.SupplierInvoiceItem;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceItemRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierReportServiceTest {

    @Mock
    private SupplierInvoiceRepository supplierInvoiceRepository;

    @Mock
    private SupplierInvoiceItemRepository supplierInvoiceItemRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private SupplierReportService reportService;

    @Test
    void getSuppliersSummary_consolidatesInvoicesBySupplierRut() {
        SupplierInvoice inv1 = SupplierInvoice.builder()
                .id(1L).supplierRut("76111222-3").supplierName("DISTRIBUIDORA SUR LTDA")
                .dteType(33).folio(1001L).issueDate(LocalDate.of(2026, 12, 1))
                .netAmount(new BigDecimal("100000.00")).taxAmount(new BigDecimal("19000.00"))
                .totalAmount(new BigDecimal("119000.00")).itemsProcessed(5)
                .importedAt(OffsetDateTime.now().minusDays(2))
                .build();
        SupplierInvoice inv2 = SupplierInvoice.builder()
                .id(2L).supplierRut("76111222-3").supplierName("DISTRIBUIDORA SUR LTDA")
                .dteType(33).folio(1045L).issueDate(LocalDate.of(2026, 12, 10))
                .netAmount(new BigDecimal("50000.00")).taxAmount(new BigDecimal("9500.00"))
                .totalAmount(new BigDecimal("59500.00")).itemsProcessed(3)
                .importedAt(OffsetDateTime.now())
                .build();

        when(supplierInvoiceRepository.findAllByOrderByImportedAtDesc()).thenReturn(List.of(inv2, inv1));

        List<SupplierSummaryResponse> summaries = reportService.getSuppliersSummary();

        assertThat(summaries).hasSize(1);
        SupplierSummaryResponse s = summaries.getFirst();
        assertThat(s.supplierRut()).isEqualTo("76111222-3");
        assertThat(s.invoiceCount()).isEqualTo(2);
        assertThat(s.totalAmount()).isEqualByComparingTo("178500.00");
        assertThat(s.totalItemsProcessed()).isEqualTo(8);
        assertThat(s.folios()).containsExactly(1045L, 1001L);
    }

    @Test
    void getEstimatedMarginReport_usesLatestXmlInvoiceCostWithCatalogFallback() {
        Product cola = new Product();
        cola.setId(1L);
        cola.setSku("BEB-COLA-350");
        cola.setName("Bebida Cola 350ml");
        cola.setUnitType(UnitType.UNIT);
        cola.setCostPrice(new BigDecimal("600.00"));
        cola.setSalePrice(new BigDecimal("1000.00"));
        cola.setStockQuantity(new BigDecimal("10.000"));

        Product bread = new Product();
        bread.setId(2L);
        bread.setSku("PAN-MARRAQ");
        bread.setName("Pan Marraqueta");
        bread.setUnitType(UnitType.WEIGHT);
        bread.setCostPrice(new BigDecimal("1200.00"));
        bread.setSalePrice(new BigDecimal("2000.00"));
        bread.setStockQuantity(new BigDecimal("5.000"));

        SupplierInvoice inv = SupplierInvoice.builder()
                .id(10L).folio(555L).supplierName("EMBOTELLADORA ANDINA").build();
        SupplierInvoiceItem latestXml = SupplierInvoiceItem.builder()
                .id(100L).invoice(inv).productId(1L).unitCost(new BigDecimal("650.00")).build();
        SupplierInvoiceItem olderXml = SupplierInvoiceItem.builder()
                .id(99L).invoice(inv).productId(1L).unitCost(new BigDecimal("500.00")).build();

        when(productRepository.findAllByIsActiveTrueOrderByNameAsc()).thenReturn(List.of(cola, bread));
        when(supplierInvoiceItemRepository.findAllWithInvoiceOrderByLatest()).thenReturn(List.of(latestXml, olderXml));

        MarginReportResponse report = reportService.getEstimatedMarginReport();

        assertThat(report.totalProductsAnalyzed()).isEqualTo(2);
        assertThat(report.productsWithXmlCost()).isEqualTo(1);

        MarginReportResponse.ProductMarginItem colaItem = report.items().get(0);
        assertThat(colaItem.costSource()).isEqualTo("XML_INVOICE");
        assertThat(colaItem.effectiveCost()).isEqualByComparingTo("650.00");
        assertThat(colaItem.unitMarginAmount()).isEqualByComparingTo("350.00");
        assertThat(colaItem.unitMarginPercent()).isEqualByComparingTo("35.00");
        assertThat(colaItem.lastInvoiceFolio()).isEqualTo(555L);

        MarginReportResponse.ProductMarginItem breadItem = report.items().get(1);
        assertThat(breadItem.costSource()).isEqualTo("CATALOG");
        assertThat(breadItem.effectiveCost()).isEqualByComparingTo("1200.00");
        assertThat(breadItem.unitMarginPercent()).isEqualByComparingTo("40.00");

        // Avg margin = (35% + 40%) / 2 = 37.50%
        assertThat(report.averageMarginPercent()).isEqualByComparingTo("37.50");
        // Total profit = 350*10 + 800*5 = 3500 + 4000 = 7500
        assertThat(report.totalEstimatedGrossProfit()).isEqualByComparingTo("7500.00");
    }
}
