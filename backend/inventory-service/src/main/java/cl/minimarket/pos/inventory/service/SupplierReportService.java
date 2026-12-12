package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.MarginReportResponse;
import cl.minimarket.pos.inventory.dto.SupplierSummaryResponse;
import cl.minimarket.pos.inventory.dto.XmlImportResponse;
import cl.minimarket.pos.inventory.model.Product;
import cl.minimarket.pos.inventory.model.SupplierInvoice;
import cl.minimarket.pos.inventory.model.SupplierInvoiceItem;
import cl.minimarket.pos.inventory.repository.ProductRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceItemRepository;
import cl.minimarket.pos.inventory.repository.SupplierInvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierReportService {

    private static final BigDecimal IVA_DIVISOR = new BigDecimal("1.19");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final SupplierInvoiceRepository supplierInvoiceRepository;
    private final SupplierInvoiceItemRepository supplierInvoiceItemRepository;
    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<SupplierSummaryResponse> getSuppliersSummary() {
        List<SupplierInvoice> invoices = supplierInvoiceRepository.findAllByOrderByImportedAtDesc();
        Map<String, List<SupplierInvoice>> byRut = new LinkedHashMap<>();
        for (SupplierInvoice inv : invoices) {
            String key = inv.getSupplierRut() != null ? inv.getSupplierRut().trim().toUpperCase() : "SIN-RUT";
            byRut.computeIfAbsent(key, k -> new ArrayList<>()).add(inv);
        }

        List<SupplierSummaryResponse> summaries = new ArrayList<>();
        for (Map.Entry<String, List<SupplierInvoice>> entry : byRut.entrySet()) {
            List<SupplierInvoice> group = entry.getValue();
            SupplierInvoice latest = group.getFirst();
            BigDecimal net = BigDecimal.ZERO;
            BigDecimal tax = BigDecimal.ZERO;
            BigDecimal total = BigDecimal.ZERO;
            int totalItems = 0;
            LocalDate maxIssueDate = null;
            OffsetDateTime maxImportedAt = null;
            List<Long> folios = new ArrayList<>();

            for (SupplierInvoice inv : group) {
                net = net.add(safe(inv.getNetAmount()));
                tax = tax.add(safe(inv.getTaxAmount()));
                total = total.add(safe(inv.getTotalAmount()));
                totalItems += inv.getItemsProcessed() != null ? inv.getItemsProcessed() : 0;
                if (inv.getIssueDate() != null && (maxIssueDate == null || inv.getIssueDate().isAfter(maxIssueDate))) {
                    maxIssueDate = inv.getIssueDate();
                }
                if (inv.getImportedAt() != null && (maxImportedAt == null || inv.getImportedAt().isAfter(maxImportedAt))) {
                    maxImportedAt = inv.getImportedAt();
                }
                if (inv.getFolio() != null) {
                    folios.add(inv.getFolio());
                }
            }

            summaries.add(new SupplierSummaryResponse(
                    entry.getKey(),
                    latest.getSupplierName(),
                    group.size(),
                    net.setScale(2, RoundingMode.HALF_UP),
                    tax.setScale(2, RoundingMode.HALF_UP),
                    total.setScale(2, RoundingMode.HALF_UP),
                    totalItems,
                    maxIssueDate,
                    maxImportedAt,
                    folios
            ));
        }

        summaries.sort(Comparator.comparing(SupplierSummaryResponse::totalAmount).reversed());
        log.info("Consulta consolidada de proveedores suppliers={}", summaries.size());
        return summaries;
    }

    @Transactional(readOnly = true)
    public List<XmlImportResponse> findInvoicesBySupplierRut(String supplierRut) {
        return supplierInvoiceRepository.findBySupplierRutIgnoreCaseOrderByImportedAtDesc(supplierRut.trim()).stream()
                .map(this::toInvoiceResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public MarginReportResponse getEstimatedMarginReport() {
        List<Product> activeProducts = productRepository.findAllByIsActiveTrueOrderByNameAsc();
        List<SupplierInvoiceItem> invoiceItems = supplierInvoiceItemRepository.findAllWithInvoiceOrderByLatest();

        Map<Long, SupplierInvoiceItem> latestItemByProduct = new LinkedHashMap<>();
        for (SupplierInvoiceItem item : invoiceItems) {
            latestItemByProduct.putIfAbsent(item.getProductId(), item);
        }

        List<MarginReportResponse.ProductMarginItem> marginItems = new ArrayList<>();
        int productsWithXmlCost = 0;
        BigDecimal sumMarginPercent = BigDecimal.ZERO;
        BigDecimal totalStockValue = BigDecimal.ZERO;
        BigDecimal totalStockCost = BigDecimal.ZERO;
        BigDecimal totalStockProfit = BigDecimal.ZERO;

        for (Product product : activeProducts) {
            SupplierInvoiceItem latestXml = latestItemByProduct.get(product.getId());
            BigDecimal lastInvoiceCost = latestXml != null ? safe(latestXml.getUnitCost()) : null;
            Long lastFolio = latestXml != null && latestXml.getInvoice() != null ? latestXml.getInvoice().getFolio() : null;
            String lastSupplier = latestXml != null && latestXml.getInvoice() != null ? latestXml.getInvoice().getSupplierName() : null;

            boolean hasXmlCost = lastInvoiceCost != null && lastInvoiceCost.compareTo(BigDecimal.ZERO) > 0;
            if (hasXmlCost) {
                productsWithXmlCost++;
            }

            BigDecimal effectiveCost = hasXmlCost ? lastInvoiceCost : safe(product.getCostPrice());
            String costSource = hasXmlCost ? "XML_INVOICE" : "CATALOG";

            BigDecimal salePrice = safe(product.getSalePrice()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal netSalePrice = salePrice.divide(IVA_DIVISOR, 2, RoundingMode.HALF_UP);
            BigDecimal unitMarginAmount = salePrice.subtract(effectiveCost).setScale(2, RoundingMode.HALF_UP);
            BigDecimal unitMarginPercent = salePrice.compareTo(BigDecimal.ZERO) > 0
                    ? unitMarginAmount.multiply(HUNDRED).divide(salePrice, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            BigDecimal netMarginAmount = netSalePrice.subtract(effectiveCost).setScale(2, RoundingMode.HALF_UP);
            BigDecimal netMarginPercent = netSalePrice.compareTo(BigDecimal.ZERO) > 0
                    ? netMarginAmount.multiply(HUNDRED).divide(netSalePrice, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            BigDecimal stock = safe(product.getStockQuantity());
            BigDecimal stockValue = salePrice.multiply(stock).setScale(2, RoundingMode.HALF_UP);
            BigDecimal stockCost = effectiveCost.multiply(stock).setScale(2, RoundingMode.HALF_UP);
            BigDecimal estimatedStockProfit = unitMarginAmount.multiply(stock).setScale(2, RoundingMode.HALF_UP);

            totalStockValue = totalStockValue.add(stockValue);
            totalStockCost = totalStockCost.add(stockCost);
            totalStockProfit = totalStockProfit.add(estimatedStockProfit);
            sumMarginPercent = sumMarginPercent.add(unitMarginPercent);

            marginItems.add(new MarginReportResponse.ProductMarginItem(
                    product.getId(),
                    product.getSku(),
                    product.getName(),
                    product.getUnitType(),
                    stock.setScale(3, RoundingMode.HALF_UP),
                    salePrice,
                    netSalePrice,
                    lastInvoiceCost != null ? lastInvoiceCost.setScale(2, RoundingMode.HALF_UP) : null,
                    lastFolio,
                    lastSupplier,
                    effectiveCost.setScale(2, RoundingMode.HALF_UP),
                    costSource,
                    unitMarginAmount,
                    unitMarginPercent,
                    netMarginAmount,
                    netMarginPercent,
                    estimatedStockProfit
            ));
        }

        BigDecimal averageMarginPercent = activeProducts.isEmpty()
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : sumMarginPercent.divide(BigDecimal.valueOf(activeProducts.size()), 2, RoundingMode.HALF_UP);

        log.info("Reporte de márgenes generado products={} withXmlCost={} avgMargin={}%",
                activeProducts.size(), productsWithXmlCost, averageMarginPercent);

        return new MarginReportResponse(
                activeProducts.size(),
                productsWithXmlCost,
                averageMarginPercent,
                totalStockValue.setScale(2, RoundingMode.HALF_UP),
                totalStockCost.setScale(2, RoundingMode.HALF_UP),
                totalStockProfit.setScale(2, RoundingMode.HALF_UP),
                marginItems
        );
    }

    private XmlImportResponse toInvoiceResponse(SupplierInvoice invoice) {
        List<XmlImportResponse.ItemResult> items = invoice.getItems().stream()
                .map(i -> new XmlImportResponse.ItemResult(
                        i.getProductId(),
                        i.getItemCode(),
                        i.getItemName(),
                        i.getQuantity(),
                        i.getUnitCost(),
                        i.getLineTotal(),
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

    private BigDecimal safe(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
