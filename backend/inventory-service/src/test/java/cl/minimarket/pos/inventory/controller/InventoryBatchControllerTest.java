package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.ExpiringBatchResponse;
import cl.minimarket.pos.inventory.exception.GlobalExceptionHandler;
import cl.minimarket.pos.inventory.service.InventoryBatchService;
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
class InventoryBatchControllerTest {

    private MockMvc mockMvc;

    @Mock
    private InventoryBatchService inventoryBatchService;

    @InjectMocks
    private InventoryBatchController controller;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void findExpiringBatches_returns200() throws Exception {
        ExpiringBatchResponse resp = new ExpiringBatchResponse(
                10L, 1L, "LAC-001", "Leche 1L", "LOTE-A",
                LocalDate.of(2026, 12, 25), 13L, false,
                new BigDecimal("20.000"), new BigDecimal("8.000"),
                new BigDecimal("750.00"), OffsetDateTime.now()
        );
        when(inventoryBatchService.findExpiringBatches(30)).thenReturn(List.of(resp));

        mockMvc.perform(get("/api/inventory/batches/expiring").param("days", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].batchNumber").value("LOTE-A"))
                .andExpect(jsonPath("$[0].daysUntilExpiration").value(13));
    }
}
