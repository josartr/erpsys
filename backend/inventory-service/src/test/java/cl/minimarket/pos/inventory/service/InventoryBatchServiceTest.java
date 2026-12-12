package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.CreateBatchRequest;
import cl.minimarket.pos.inventory.dto.ExpiringBatchResponse;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryBatchServiceTest {

    @Mock
    private InventoryBatchRepository inventoryBatchRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private InventoryBatchService batchService;

    @Test
    void findExpiringBatches_returnsExpiringAndExpiredBatchesWithDaysCount() {
        LocalDate today = LocalDate.now(ZoneId.of("America/Santiago"));
        Product milk = new Product();
        milk.setId(1L);
        milk.setSku("LAC-001");
        milk.setName("Leche Entera 1L");
        milk.setUnitType(UnitType.UNIT);

        InventoryBatch soonBatch = InventoryBatch.builder()
                .id(10L).productId(1L).batchNumber("LOTE-A")
                .expirationDate(today.plusDays(10))
                .initialQuantity(new BigDecimal("20.000"))
                .currentQuantity(new BigDecimal("8.000"))
                .costPrice(new BigDecimal("750.00"))
                .build();

        InventoryBatch expiredBatch = InventoryBatch.builder()
                .id(11L).productId(1L).batchNumber("LOTE-OLD")
                .expirationDate(today.minusDays(2))
                .initialQuantity(new BigDecimal("10.000"))
                .currentQuantity(new BigDecimal("3.000"))
                .costPrice(new BigDecimal("700.00"))
                .build();

        when(inventoryBatchRepository.findExpiringWithStock(today.plusDays(30)))
                .thenReturn(List.of(expiredBatch, soonBatch));
        when(productRepository.findAllById(any())).thenReturn(List.of(milk));

        List<ExpiringBatchResponse> result = batchService.findExpiringBatches(30);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).batchNumber()).isEqualTo("LOTE-OLD");
        assertThat(result.get(0).expired()).isTrue();
        assertThat(result.get(0).daysUntilExpiration()).isEqualTo(-2L);
        assertThat(result.get(1).batchNumber()).isEqualTo("LOTE-A");
        assertThat(result.get(1).expired()).isFalse();
        assertThat(result.get(1).daysUntilExpiration()).isEqualTo(10L);
        assertThat(result.get(1).productName()).isEqualTo("Leche Entera 1L");
    }

    @Test
    void findExpiringBatches_rejectsNegativeDays() {
        assertThatThrownBy(() -> batchService.findExpiringBatches(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createBatch_savesBatchAndIncrementsProductStock() {
        Product yogurt = new Product();
        yogurt.setId(2L);
        yogurt.setSku("YOG-001");
        yogurt.setName("Yogurt Batido 125g");
        yogurt.setUnitType(UnitType.UNIT);
        yogurt.setCostPrice(new BigDecimal("250.00"));
        yogurt.setSalePrice(new BigDecimal("450.00"));
        yogurt.setStockQuantity(new BigDecimal("10.000"));

        when(productRepository.findByIdAndIsActiveTrue(2L)).thenReturn(Optional.of(yogurt));
        when(inventoryBatchRepository.existsByProductIdAndBatchNumber(2L, "LOTE-2026-12")).thenReturn(false);
        when(inventoryBatchRepository.save(any(InventoryBatch.class))).thenAnswer(inv -> {
            InventoryBatch b = inv.getArgument(0);
            b.setId(50L);
            return b;
        });

        LocalDate expDate = LocalDate.now(ZoneId.of("America/Santiago")).plusDays(15);
        ExpiringBatchResponse resp = batchService.createBatch(new CreateBatchRequest(
                2L, "LOTE-2026-12", expDate, new BigDecimal("24.000"), new BigDecimal("260.00")
        ));

        assertThat(resp.batchId()).isEqualTo(50L);
        assertThat(resp.currentQuantity()).isEqualByComparingTo("24.000");
        assertThat(yogurt.getStockQuantity()).isEqualByComparingTo("34.000");
        assertThat(yogurt.getCostPrice()).isEqualByComparingTo("260.00");
        verify(productRepository).save(yogurt);
    }
}
