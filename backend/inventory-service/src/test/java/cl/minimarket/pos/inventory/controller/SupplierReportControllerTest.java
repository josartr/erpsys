package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.MarginReportResponse;
import cl.minimarket.pos.inventory.dto.SupplierSummaryResponse;
import cl.minimarket.pos.inventory.exception.GlobalExceptionHandler;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.service.SupplierReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SupplierReportControllerTest {

    private MockMvc mockMvc;

    @Mock
    private SupplierReportService supplierReportService;

    @InjectMocks
    private SupplierReportController controller;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getSuppliersSummary_returns200() throws Exception {
        SupplierSummaryResponse summary = new SupplierSummaryResponse(
                "76111222-3", "DISTRIBUIDORA SUR LTDA", 2,
                new BigDecimal("150000.00"), new BigDecimal("28500.00"), new BigDecimal("178500.00"),
                8, LocalDate.of(2026, 12, 10), OffsetDateTime.now(), List.of(1045L, 1001L)
        );
        when(supplierReportService.getSuppliersSummary()).thenReturn(List.of(summary));

        mockMvc.perform(get("/api/inventory/suppliers/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].supplierRut").value("76111222-3"))
                .andExpect(jsonPath("$[0].invoiceCount").value(2));
    }

    @Test
    void getEstimatedMarginReport_returns200() throws Exception {
        MarginReportResponse report = new MarginReportResponse(
                1, 1, new BigDecimal("35.00"),
                new BigDecimal("10000.00"), new BigDecimal("6500.00"), new BigDecimal("3500.00"),
                List.of(new MarginReportResponse.ProductMarginItem(
                        1L, "BEB-COLA-350", "Bebida Cola", UnitType.UNIT,
                        new BigDecimal("10.000"), new BigDecimal("1000.00"), new BigDecimal("840.34"),
                        new BigDecimal("650.00"), 555L, "ANDINA", new BigDecimal("650.00"), "XML_INVOICE",
                        new BigDecimal("350.00"), new BigDecimal("35.00"),
                        new BigDecimal("190.34"), new BigDecimal("22.65"), new BigDecimal("3500.00")
                ))
        );
        when(supplierReportService.getEstimatedMarginReport()).thenReturn(report);

        mockMvc.perform(get("/api/inventory/reports/margins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProductsAnalyzed").value(1))
                .andExpect(jsonPath("$.items[0].costSource").value("XML_INVOICE"));
    }
}
