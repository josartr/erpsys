package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.CreateBarcodeRequest;
import cl.minimarket.pos.inventory.dto.CreateProductRequest;
import cl.minimarket.pos.inventory.dto.PosProductResponse;
import cl.minimarket.pos.inventory.dto.StockDeductRequest;
import cl.minimarket.pos.inventory.dto.StockRestoreRequest;
import cl.minimarket.pos.inventory.exception.DuplicateProductException;
import cl.minimarket.pos.inventory.exception.ProductNotFoundException;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.ProductBarcode;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductBarcodeRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductBarcodeRepository productBarcodeRepository;

    @Mock
    private InventoryBatchRepository inventoryBatchRepository;

    @InjectMocks
    private ProductService productService;

    @Test
    void scanByCode_usesOverrideSalePriceWhenPresent() {
        Product product = new Product();
        product.setId(1L);
        product.setSku("BEB-COLA-350");
        product.setName("Bebida Cola Lata 350ml");
        product.setUnitType(UnitType.UNIT);
        product.setSalePrice(new BigDecimal("1000.00"));
        product.setStockQuantity(new BigDecimal("120.000"));

        ProductBarcode packBarcode = new ProductBarcode();
        packBarcode.setProduct(product);
        packBarcode.setBarcode("7801610001066");
        packBarcode.setPackName("Pack 6 Latas");
        packBarcode.setConversionFactor(new BigDecimal("6.000"));
        packBarcode.setOverrideSalePrice(new BigDecimal("5400.00"));

        when(productBarcodeRepository.findActiveByBarcodeWithProduct("7801610001066"))
                .thenReturn(Optional.of(packBarcode));

        PosProductResponse response = productService.scanByCode("7801610001066");

        assertThat(response.productId()).isEqualTo(1L);
        assertThat(response.finalPrice()).isEqualByComparingTo("5400.00");
        assertThat(response.conversionFactor()).isEqualByComparingTo("6.000");
        assertThat(response.packName()).isEqualTo("Pack 6 Latas");
    }

    @Test
    void scanByCode_calculatesPriceWithConversionFactorWhenOverrideIsNull() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Agua Mineral 500ml");
        product.setUnitType(UnitType.UNIT);
        product.setSalePrice(new BigDecimal("800.00"));
        product.setStockQuantity(new BigDecimal("50.000"));

        ProductBarcode packBarcode = new ProductBarcode();
        packBarcode.setProduct(product);
        packBarcode.setBarcode("7800000000060");
        packBarcode.setPackName("Pack 6");
        packBarcode.setConversionFactor(new BigDecimal("6.000"));
        packBarcode.setOverrideSalePrice(null);

        when(productBarcodeRepository.findActiveByBarcodeWithProduct("7800000000060"))
                .thenReturn(Optional.of(packBarcode));

        PosProductResponse response = productService.scanByCode("7800000000060");

        assertThat(response.finalPrice()).isEqualByComparingTo("4800.00");
    }

    @Test
    void scanByCode_fallsBackToPluCodeWhenBarcodeNotFound() {
        Product bread = new Product();
        bread.setId(2L);
        bread.setSku("PAN-MARRAQ-KG");
        bread.setPluCode("101");
        bread.setName("Pan Marraqueta");
        bread.setUnitType(UnitType.WEIGHT);
        bread.setSalePrice(new BigDecimal("2190.00"));
        bread.setStockQuantity(new BigDecimal("45.500"));

        when(productBarcodeRepository.findActiveByBarcodeWithProduct("101"))
                .thenReturn(Optional.empty());
        when(productRepository.findByPluCodeAndIsActiveTrue("101"))
                .thenReturn(Optional.of(bread));

        PosProductResponse response = productService.scanByCode("101");

        assertThat(response.pluCode()).isEqualTo("101");
        assertThat(response.unitType()).isEqualTo(UnitType.WEIGHT);
        assertThat(response.finalPrice()).isEqualByComparingTo("2190.00");
    }

    @Test
    void scanByCode_throwsWhenNotFound() {
        when(productBarcodeRepository.findActiveByBarcodeWithProduct("99999"))
                .thenReturn(Optional.empty());
        when(productRepository.findByPluCodeAndIsActiveTrue("99999"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.scanByCode("99999"))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void createProduct_savesProductAndBarcodes() {
        CreateProductRequest request = new CreateProductRequest(
                1L,
                "ARR-GDO-1KG",
                null,
                "Arroz Grado 1 1Kg",
                "Arroz largo ancho",
                UnitType.UNIT,
                new BigDecimal("950.00"),
                new BigDecimal("1490.00"),
                new BigDecimal("30.000"),
                new BigDecimal("5.000"),
                List.of(new CreateBarcodeRequest("7801234567890", "Unidad 1Kg", BigDecimal.ONE, null, true))
        );

        when(productRepository.existsBySku("ARR-GDO-1KG")).thenReturn(false);
        when(productBarcodeRepository.existsByBarcode("7801234567890")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });

        PosProductResponse response = productService.createProduct(request);

        assertThat(response.productId()).isEqualTo(10L);
        assertThat(response.scannedCode()).isEqualTo("7801234567890");
        assertThat(response.finalPrice()).isEqualByComparingTo("1490.00");
    }

    @Test
    void createProduct_throwsWhenDuplicateSku() {
        CreateProductRequest request = new CreateProductRequest(
                1L, "DUP-SKU", null, "Dup", null, UnitType.UNIT,
                BigDecimal.ZERO, new BigDecimal("500.00"), BigDecimal.TEN, BigDecimal.ONE, List.of()
        );
        when(productRepository.existsBySku("DUP-SKU")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(request))
                .isInstanceOf(DuplicateProductException.class);
    }

    @Test
    void findAll_and_findLowStock_returnProducts() {
        Product p = new Product();
        p.setId(1L);
        p.setSku("SKU-1");
        p.setName("Leche 1L");
        p.setUnitType(UnitType.UNIT);
        p.setSalePrice(new BigDecimal("1100.00"));
        p.setStockQuantity(new BigDecimal("3.000"));

        when(productRepository.findAllByIsActiveTrueOrderByNameAsc()).thenReturn(List.of(p));
        when(productRepository.findLowStockProducts()).thenReturn(List.of(p));

        assertThat(productService.findAll()).hasSize(1);
        assertThat(productService.findLowStock(null)).hasSize(1);
    }

    @Test
    void updateStock_and_deleteProduct_persistChanges() {
        Product p = new Product();
        p.setId(3L);
        p.setSku("SKU-3");
        p.setName("Azúcar 1Kg");
        p.setUnitType(UnitType.UNIT);
        p.setSalePrice(new BigDecimal("1300.00"));
        p.setStockQuantity(new BigDecimal("10.000"));
        p.setIsActive(Boolean.TRUE);

        when(productRepository.findByIdAndIsActiveTrue(3L)).thenReturn(Optional.of(p));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        PosProductResponse updated = productService.updateStock(3L, new BigDecimal("25.000"));
        assertThat(updated.stockQuantity()).isEqualByComparingTo("25.000");

        productService.deleteProduct(3L);
        assertThat(p.getIsActive()).isFalse();
        verify(productRepository, org.mockito.Mockito.times(2)).save(p);
    }

    @Test
    void deductStock_deductsBatchesInFefoOrder() {
        Product p = new Product();
        p.setId(5L);
        p.setSku("LAC-005");
        p.setName("Leche 1L");
        p.setUnitType(UnitType.UNIT);
        p.setSalePrice(new BigDecimal("1100.00"));
        p.setStockQuantity(new BigDecimal("15.000"));
        p.setIsActive(Boolean.TRUE);

        InventoryBatch soonest = InventoryBatch.builder()
                .id(1L).productId(5L).batchNumber("L1")
                .expirationDate(LocalDate.of(2026, 12, 20))
                .initialQuantity(new BigDecimal("5.000"))
                .currentQuantity(new BigDecimal("4.000"))
                .build();
        InventoryBatch later = InventoryBatch.builder()
                .id(2L).productId(5L).batchNumber("L2")
                .expirationDate(LocalDate.of(2027, 2, 1))
                .initialQuantity(new BigDecimal("10.000"))
                .currentQuantity(new BigDecimal("10.000"))
                .build();

        when(productRepository.findByIdAndIsActiveTrue(5L)).thenReturn(Optional.of(p));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(inventoryBatchRepository.findAvailableForFefo(5L)).thenReturn(List.of(soonest, later));

        StockDeductRequest req = new StockDeductRequest(List.of(
                new StockDeductRequest.Item(5L, new BigDecimal("1.000"), new BigDecimal("6.000"))
        ));

        List<PosProductResponse> res = productService.deductStock(req);

        assertThat(res).hasSize(1);
        assertThat(res.getFirst().stockQuantity()).isEqualByComparingTo("9.000");
        // FEFO: 4 taken from soonest (depleted to 0), remaining 2 taken from later (10 -> 8)
        assertThat(soonest.getCurrentQuantity()).isEqualByComparingTo("0.000");
        assertThat(later.getCurrentQuantity()).isEqualByComparingTo("8.000");
        verify(inventoryBatchRepository).save(soonest);
        verify(inventoryBatchRepository).save(later);
    }

    @Test
    void restoreStock_restoresProductAndDepletedBatches() {
        Product p = new Product();
        p.setId(5L);
        p.setSku("LAC-005");
        p.setName("Leche 1L");
        p.setUnitType(UnitType.UNIT);
        p.setSalePrice(new BigDecimal("1100.00"));
        p.setStockQuantity(new BigDecimal("9.000"));
        p.setIsActive(Boolean.TRUE);

        InventoryBatch depletedLater = InventoryBatch.builder()
                .id(2L).productId(5L).batchNumber("L2")
                .expirationDate(LocalDate.of(2027, 2, 1))
                .initialQuantity(new BigDecimal("10.000"))
                .currentQuantity(new BigDecimal("8.000"))
                .build();
        InventoryBatch depletedSoonest = InventoryBatch.builder()
                .id(1L).productId(5L).batchNumber("L1")
                .expirationDate(LocalDate.of(2026, 12, 20))
                .initialQuantity(new BigDecimal("5.000"))
                .currentQuantity(new BigDecimal("0.000"))
                .build();

        when(productRepository.findById(5L)).thenReturn(Optional.of(p));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(inventoryBatchRepository.findDepletedForRestore(5L)).thenReturn(List.of(depletedLater, depletedSoonest));

        StockRestoreRequest req = new StockRestoreRequest(List.of(
                new StockRestoreRequest.Item(5L, new BigDecimal("1.000"), new BigDecimal("6.000"))
        ));

        List<PosProductResponse> res = productService.restoreStock(req);

        assertThat(res.getFirst().stockQuantity()).isEqualByComparingTo("15.000");
        assertThat(depletedLater.getCurrentQuantity()).isEqualByComparingTo("10.000");
        assertThat(depletedSoonest.getCurrentQuantity()).isEqualByComparingTo("4.000");
        verify(inventoryBatchRepository).save(depletedLater);
        verify(inventoryBatchRepository).save(depletedSoonest);
    }
}
