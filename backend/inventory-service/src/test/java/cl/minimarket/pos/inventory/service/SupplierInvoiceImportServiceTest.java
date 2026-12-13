package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.ParsedSupplierInvoice;
import cl.minimarket.pos.inventory.dto.XmlImportResponse;
import cl.minimarket.pos.inventory.exception.DuplicateProductException;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.ProductBarcode;
import cl.minimarket.pos.inventory.model.SupplierInvoice;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductBarcodeRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierInvoiceImportServiceTest {

    @Mock
    private SupplierXmlParser xmlParser;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductBarcodeRepository productBarcodeRepository;

    @Mock
    private InventoryBatchRepository inventoryBatchRepository;

    @Mock
    private SupplierInvoiceRepository supplierInvoiceRepository;

    @InjectMocks
    private SupplierInvoiceImportService importService;

    @Test
    void importXml_updatesExistingAndCreatesNewProductsWithBatches() {
        byte[] xml = "<DTE/>".getBytes(StandardCharsets.UTF_8);
        ParsedSupplierInvoice parsed = new ParsedSupplierInvoice(
                "76543210-K", "Proveedor Demo SpA", 33, 55001L, LocalDate.of(2026, 12, 10),
                new BigDecimal("45000"), new BigDecimal("8550"), new BigDecimal("53550"),
                List.of(
                        new ParsedSupplierInvoice.ParsedLine(1, "7801610001011", "Bebida Cola", new BigDecimal("24"), new BigDecimal("600"), new BigDecimal("14400")),
                        new ParsedSupplierInvoice.ParsedLine(2, "7809998887776", "Aceite 1L", new BigDecimal("10"), new BigDecimal("1200"), new BigDecimal("12000"))
                )
        );

        Product existing = new Product();
        existing.setId(1L);
        existing.setSku("BEB-COLA-350");
        existing.setName("Bebida Cola");
        existing.setUnitType(UnitType.UNIT);
        existing.setSalePrice(new BigDecimal("1000.00"));
        existing.setStockQuantity(new BigDecimal("100.000"));
        ProductBarcode bc = new ProductBarcode();
        bc.setProduct(existing);
        bc.setBarcode("7801610001011");

        when(xmlParser.parse(xml)).thenReturn(parsed);
        when(supplierInvoiceRepository.existsBySupplierRutAndDteTypeAndFolio("76543210-K", 33, 55001L)).thenReturn(false);
        when(productBarcodeRepository.findActiveByBarcodeWithProduct("7801610001011")).thenReturn(Optional.of(bc));
        when(productBarcodeRepository.findActiveByBarcodeWithProduct("7809998887776")).thenReturn(Optional.empty());
        when(productRepository.findBySkuAndIsActiveTrue("7809998887776")).thenReturn(Optional.empty());
        when(productRepository.findByNameIgnoreCaseAndIsActiveTrue("Aceite 1L")).thenReturn(Optional.empty());
        when(productRepository.existsBySku("7809998887776")).thenReturn(false);
        when(productBarcodeRepository.existsByBarcode("7809998887776")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            if (p.getId() == null) p.setId(2L);
            return p;
        });
        when(supplierInvoiceRepository.save(any(SupplierInvoice.class))).thenAnswer(inv -> {
            SupplierInvoice invObj = inv.getArgument(0);
            invObj.setId(10L);
            return invObj;
        });

        XmlImportResponse response = importService.importXml(xml, "admin@minimarket.cl");

        assertThat(response.invoiceId()).isEqualTo(10L);
        assertThat(response.productsUpdated()).isEqualTo(1);
        assertThat(response.productsCreated()).isEqualTo(1);
        assertThat(existing.getStockQuantity()).isEqualByComparingTo("124.000");
        verify(inventoryBatchRepository, times(2)).save(any(InventoryBatch.class));
    }

    @Test
    void importXml_throwsConflictWhenInvoiceAlreadyImported() {
        byte[] xml = "<DTE/>".getBytes(StandardCharsets.UTF_8);
        ParsedSupplierInvoice parsed = new ParsedSupplierInvoice(
                "76543210-K", "Proveedor", 33, 100L, LocalDate.now(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of()
        );
        when(xmlParser.parse(xml)).thenReturn(parsed);
        when(supplierInvoiceRepository.existsBySupplierRutAndDteTypeAndFolio("76543210-K", 33, 100L)).thenReturn(true);

        assertThatThrownBy(() -> importService.importXml(xml, "admin@minimarket.cl"))
                .isInstanceOf(DuplicateProductException.class);
    }

    @Test
    void importXmlBatch_importsValidDocumentsAndReportsDuplicatesIndividually() {
        byte[] xml = "<EnvioDTE/>".getBytes(StandardCharsets.UTF_8);
        ParsedSupplierInvoice doc1 = new ParsedSupplierInvoice(
                "76111111-1", "Proveedor Uno", 33, 201L, LocalDate.of(2026, 12, 10),
                new BigDecimal("1000"), new BigDecimal("190"), new BigDecimal("1190"),
                List.of(new ParsedSupplierInvoice.ParsedLine(1, "7801111111111", "EAN13", "Producto Uno",
                        BigDecimal.ONE, new BigDecimal("1000"), null, null, new BigDecimal("1000"), new BigDecimal("1000"), false))
        );
        ParsedSupplierInvoice doc2Dup = new ParsedSupplierInvoice(
                "76222222-2", "Proveedor Dos", 33, 202L, LocalDate.of(2026, 12, 11),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of()
        );

        when(xmlParser.parseAll(xml)).thenReturn(List.of(doc1, doc2Dup));
        when(supplierInvoiceRepository.existsBySupplierRutAndDteTypeAndFolio("76111111-1", 33, 201L)).thenReturn(false);
        when(supplierInvoiceRepository.existsBySupplierRutAndDteTypeAndFolio("76222222-2", 33, 202L)).thenReturn(true);
        when(productBarcodeRepository.findActiveByBarcodeWithProduct("7801111111111")).thenReturn(Optional.empty());
        when(productRepository.findBySkuAndIsActiveTrue("7801111111111")).thenReturn(Optional.empty());
        when(productRepository.findByNameIgnoreCaseAndIsActiveTrue("Producto Uno")).thenReturn(Optional.empty());
        when(productRepository.existsBySku("7801111111111")).thenReturn(false);
        when(productBarcodeRepository.existsByBarcode("7801111111111")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(50L);
            return p;
        });
        when(supplierInvoiceRepository.save(any(SupplierInvoice.class))).thenAnswer(inv -> {
            SupplierInvoice s = inv.getArgument(0);
            s.setId(99L);
            return s;
        });

        var batch = importService.importXmlBatch(xml, "admin@minimarket.cl");

        assertThat(batch.totalDocuments()).isEqualTo(2);
        assertThat(batch.importedCount()).isEqualTo(1);
        assertThat(batch.failedCount()).isEqualTo(1);
        assertThat(batch.imported().get(0).folio()).isEqualTo(201L);
        assertThat(batch.errors().get(0).folio()).isEqualTo(202L);
    }
}
