package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.ParsedSupplierInvoice;
import cl.minimarket.pos.inventory.dto.XmlImportResponse;
import cl.minimarket.pos.inventory.exception.DuplicateProductException;
import cl.minimarket.pos.inventory.exception.ProductNotFoundException;
import cl.minimarket.pos.inventory.model.InventoryBatch;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.ProductBarcode;
import cl.minimarket.pos.inventory.model.SupplierInvoice;
import cl.minimarket.pos.inventory.model.SupplierInvoiceItem;
import cl.minimarket.pos.inventory.model.UnitType;
import cl.minimarket.pos.inventory.repository.InventoryBatchRepository;
import cl.minimarket.pos.inventory.repository.ProductBarcodeRepository;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierInvoiceImportService {

    private static final BigDecimal DEFAULT_MARGIN_MULTIPLIER = new BigDecimal("1.35");

    private final SupplierXmlParser xmlParser;
    private final ProductRepository productRepository;
    private final ProductBarcodeRepository productBarcodeRepository;
    private final InventoryBatchRepository inventoryBatchRepository;
    private final SupplierInvoiceRepository supplierInvoiceRepository;

    @Transactional
    public XmlImportResponse importXml(byte[] xmlBytes, String importedBy) {
        ParsedSupplierInvoice parsed = xmlParser.parse(xmlBytes);
        return importParsedInvoice(parsed, importedBy);
    }

    /**
     * Importa todos los documentos <Documento> de un <EnvioDTE> (o DTE único).
     * Los documentos duplicados o con error se reportan individualmente sin abortar los válidos.
     */
    @Transactional
    public cl.minimarket.pos.inventory.dto.XmlBatchImportResponse importXmlBatch(byte[] xmlBytes, String importedBy) {
        List<ParsedSupplierInvoice> documents = xmlParser.parseAll(xmlBytes);
        List<XmlImportResponse> imported = new java.util.ArrayList<>();
        List<cl.minimarket.pos.inventory.dto.XmlBatchImportResponse.BatchError> errors = new java.util.ArrayList<>();

        for (int i = 0; i < documents.size(); i++) {
            ParsedSupplierInvoice parsed = documents.get(i);
            try {
                imported.add(importParsedInvoice(parsed, importedBy));
            } catch (Exception ex) {
                log.warn("Documento #{} (DTE {} folio {} RUT {}) omitido en importación batch: {}",
                        i + 1, parsed.dteType(), parsed.folio(), parsed.supplierRut(), ex.getMessage());
                errors.add(new cl.minimarket.pos.inventory.dto.XmlBatchImportResponse.BatchError(
                        i + 1,
                        parsed.dteType(),
                        parsed.folio(),
                        parsed.supplierRut(),
                        ex.getMessage()
                ));
            }
        }

        return new cl.minimarket.pos.inventory.dto.XmlBatchImportResponse(
                documents.size(),
                imported.size(),
                errors.size(),
                imported,
                errors
        );
    }

    private XmlImportResponse importParsedInvoice(ParsedSupplierInvoice parsed, String importedBy) {
        if (supplierInvoiceRepository.existsBySupplierRutAndDteTypeAndFolio(
                parsed.supplierRut(), parsed.dteType(), parsed.folio())) {
            throw new DuplicateProductException(
                    "La factura DTE " + parsed.dteType() + " folio " + parsed.folio()
                            + " del proveedor " + parsed.supplierRut() + " ya fue importada anteriormente");
        }

        SupplierInvoice invoice = SupplierInvoice.builder()
                .supplierRut(parsed.supplierRut())
                .supplierName(parsed.supplierName())
                .dteType(parsed.dteType())
                .folio(parsed.folio())
                .issueDate(parsed.issueDate())
                .netAmount(parsed.netAmount())
                .taxAmount(parsed.taxAmount())
                .totalAmount(parsed.totalAmount())
                .itemsProcessed(parsed.lines().size())
                .importedBy(importedBy)
                .build();

        int updatedCount = 0;
        int createdCount = 0;

        for (ParsedSupplierInvoice.ParsedLine line : parsed.lines()) {
            Optional<Product> existing = resolveExistingProduct(line.itemCode(), line.itemName());
            Product product;
            String action;

            if (existing.isPresent()) {
                product = existing.get();
                product.setStockQuantity(product.getStockQuantity().add(line.quantity()));
                if (line.unitCost().compareTo(BigDecimal.ZERO) > 0) {
                    product.setCostPrice(line.unitCost());
                }
                product = productRepository.save(product);
                action = "UPDATED_STOCK";
                updatedCount++;
            } else {
                product = createProductFromInvoiceLine(parsed.folio(), line);
                action = "CREATED_PRODUCT";
                createdCount++;
            }

            InventoryBatch batch = InventoryBatch.builder()
                    .productId(product.getId())
                    .batchNumber("FAC-" + parsed.folio() + "-L" + line.lineNumber())
                    .initialQuantity(line.quantity())
                    .currentQuantity(line.quantity())
                    .costPrice(line.unitCost())
                    .build();
            inventoryBatchRepository.save(batch);

            SupplierInvoiceItem invoiceItem = SupplierInvoiceItem.builder()
                    .productId(product.getId())
                    .itemCode(line.itemCode())
                    .itemCodeType(line.itemCodeType())
                    .itemName(line.itemName())
                    .quantity(line.quantity())
                    .unitCost(line.unitCost())
                    .lineTotal(line.lineTotal())
                    .isExempt(line.exempt())
                    .action(action)
                    .build();
            invoice.addItem(invoiceItem);
        }

        SupplierInvoice saved = supplierInvoiceRepository.save(invoice);
        log.info("Factura XML importada id={} rut={} folio={} updated={} created={}",
                saved.getId(), saved.getSupplierRut(), saved.getFolio(), updatedCount, createdCount);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<XmlImportResponse> findAll() {
        return supplierInvoiceRepository.findAllByOrderByImportedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public XmlImportResponse findById(Long id) {
        SupplierInvoice invoice = supplierInvoiceRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Factura de proveedor no encontrada con id: " + id));
        return toResponse(invoice);
    }

    private Optional<Product> resolveExistingProduct(String itemCode, String itemName) {
        if (itemCode != null && !itemCode.isBlank()) {
            Optional<Product> byBarcode = productBarcodeRepository.findActiveByBarcodeWithProduct(itemCode)
                    .map(ProductBarcode::getProduct);
            if (byBarcode.isPresent()) {
                return byBarcode;
            }
            Optional<Product> bySku = productRepository.findBySkuAndIsActiveTrue(itemCode);
            if (bySku.isPresent()) {
                return bySku;
            }
        }
        return productRepository.findByNameIgnoreCaseAndIsActiveTrue(itemName);
    }

    private Product createProductFromInvoiceLine(long folio, ParsedSupplierInvoice.ParsedLine line) {
        String sku = (line.itemCode() != null && !line.itemCode().isBlank() && !productRepository.existsBySku(line.itemCode()))
                ? line.itemCode()
                : "XML-" + folio + "-" + line.lineNumber();

        BigDecimal unitCost = line.unitCost().setScale(2, RoundingMode.HALF_UP);
        BigDecimal suggestedSalePrice = unitCost.multiply(DEFAULT_MARGIN_MULTIPLIER).setScale(2, RoundingMode.HALF_UP);

        Product product = new Product();
        product.setSku(sku);
        product.setName(line.itemName());
        product.setDescription("Importado desde Factura XML SII folio " + folio);
        product.setUnitType(UnitType.UNIT);
        product.setCostPrice(unitCost);
        product.setSalePrice(suggestedSalePrice);
        product.setStockQuantity(line.quantity().setScale(3, RoundingMode.HALF_UP));
        product.setMinStock(BigDecimal.valueOf(5).setScale(3, RoundingMode.HALF_UP));
        product.setIsActive(Boolean.TRUE);

        if (line.itemCode() != null && line.itemCode().matches("\\d{8,14}")
                && !productBarcodeRepository.existsByBarcode(line.itemCode())) {
            ProductBarcode barcode = new ProductBarcode();
            barcode.setBarcode(line.itemCode());
            barcode.setPackName("Unidad");
            barcode.setConversionFactor(BigDecimal.ONE.setScale(3, RoundingMode.UNNECESSARY));
            barcode.setIsPrimary(Boolean.TRUE);
            product.addBarcode(barcode);
        }

        return productRepository.save(product);
    }

    private XmlImportResponse toResponse(SupplierInvoice invoice) {
        List<XmlImportResponse.ItemResult> items = invoice.getItems().stream()
                .map(i -> new XmlImportResponse.ItemResult(
                        i.getProductId(),
                        i.getItemCode(),
                        i.getItemCodeType(),
                        i.getItemName(),
                        i.getQuantity(),
                        i.getUnitCost(),
                        i.getLineTotal(),
                        Boolean.TRUE.equals(i.getIsExempt()),
                        i.getAction()
                ))
                .toList();
        int updated = (int) items.stream().filter(i -> "UPDATED_STOCK".equals(i.action())).count();
        int created = (int) items.stream().filter(i -> "CREATED_PRODUCT".equals(i.action())).count();

        return new XmlImportResponse(
                invoice.getId(),
                invoice.getSupplierRut(),
                invoice.getSupplierName(),
                invoice.getDteType(),
                invoice.getFolio(),
                invoice.getIssueDate(),
                invoice.getNetAmount(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                updated,
                created,
                invoice.getImportedAt(),
                items
        );
    }
}
