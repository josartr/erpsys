package cl.minimarket.pos.sales.service;

import cl.minimarket.pos.sales.client.DteSiiClient;
import cl.minimarket.pos.sales.client.InventoryClient;
import cl.minimarket.pos.sales.dto.CancelSaleRequest;
import cl.minimarket.pos.sales.dto.CreateSaleRequest;
import cl.minimarket.pos.sales.dto.DailySalesSummaryResponse;
import cl.minimarket.pos.sales.dto.SaleResponse;
import cl.minimarket.pos.sales.exception.ResourceNotFoundException;
import cl.minimarket.pos.sales.model.CashShift;
import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.Sale;
import cl.minimarket.pos.sales.model.SaleItem;
import cl.minimarket.pos.sales.model.SaleStatus;
import cl.minimarket.pos.sales.model.ShiftStatus;
import cl.minimarket.pos.sales.repository.CashShiftRepository;
import cl.minimarket.pos.sales.repository.SaleRepository;
import cl.minimarket.pos.sales.security.JwtUserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SaleService {

    private static final BigDecimal IVA_DIVISOR = new BigDecimal("1.19");

    private final SaleRepository saleRepository;
    private final CashShiftRepository cashShiftRepository;
    private final InventoryClient inventoryClient;
    private final DteSiiClient dteSiiClient;

    @Transactional
    public SaleResponse createSale(CreateSaleRequest request, JwtUserPrincipal principal) {
        CashShift shift = cashShiftRepository.findById(request.cashShiftId())
                .orElseThrow(() -> new ResourceNotFoundException("Turno de caja no encontrado: " + request.cashShiftId()));
        if (shift.getStatus() != ShiftStatus.OPEN) {
            throw new IllegalStateException("No se puede registrar una venta en un turno cerrado");
        }

        // 1. Descontar stock en inventory-service antes de cerrar la venta
        List<InventoryClient.StockItem> stockItems = request.items().stream()
                .map(i -> new InventoryClient.StockItem(
                        i.productId(),
                        i.quantity(),
                        i.conversionFactor() != null ? i.conversionFactor() : BigDecimal.ONE
                ))
                .toList();
        inventoryClient.deductStock(stockItems, principal.rawToken());

        // 2. Calcular totales (precios POS en Chile incluyen IVA 19%)
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        boolean isJunaeb = request.paymentMethod() == PaymentMethod.JUNAEB;
        int resolvedDteType = request.dteType() != null
                ? request.dteType()
                : (isJunaeb ? 0 : 39);

        String junaebVoucherCode = null;
        String junaebProvider = null;
        String junaebBeneficiaryRut = null;
        String junaebCardLast4 = null;
        if (isJunaeb) {
            junaebVoucherCode = (request.junaebVoucherCode() != null && !request.junaebVoucherCode().isBlank())
                    ? request.junaebVoucherCode().trim().toUpperCase()
                    : generateJunaebVoucherCode();
            junaebProvider = (request.junaebProvider() != null && !request.junaebProvider().isBlank())
                    ? request.junaebProvider().trim().toUpperCase()
                    : "EDENRED";
            junaebBeneficiaryRut = (request.junaebBeneficiaryRut() != null && !request.junaebBeneficiaryRut().isBlank())
                    ? request.junaebBeneficiaryRut().trim().toUpperCase()
                    : null;
            junaebCardLast4 = (request.junaebCardLast4() != null && !request.junaebCardLast4().isBlank())
                    ? request.junaebCardLast4().trim()
                    : null;
        }

        Sale sale = Sale.builder()
                .cashShiftId(shift.getId())
                .userId(principal.userId())
                .saleNumber(generateSaleNumber())
                .paymentMethod(request.paymentMethod())
                .siiDteType(resolvedDteType)
                .siiStatus(resolvedDteType > 0 ? "PENDING" : "NOT_APPLICABLE")
                .status(SaleStatus.COMPLETED)
                .junaebVoucherCode(junaebVoucherCode)
                .junaebProvider(junaebProvider)
                .junaebBeneficiaryRut(junaebBeneficiaryRut)
                .junaebCardLast4(junaebCardLast4)
                .build();

        for (CreateSaleRequest.ItemRequest itemReq : request.items()) {
            BigDecimal discount = itemReq.discountAmount() != null ? itemReq.discountAmount() : BigDecimal.ZERO;
            BigDecimal rawLine = itemReq.unitPrice().multiply(itemReq.quantity()).subtract(discount);
            if (rawLine.compareTo(BigDecimal.ZERO) < 0) {
                rawLine = BigDecimal.ZERO;
            }
            BigDecimal lineTotal = rawLine.setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineNet = lineTotal.divide(IVA_DIVISOR, 2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineTotal.subtract(lineNet);

            SaleItem item = SaleItem.builder()
                    .productId(itemReq.productId())
                    .barcodeScanned(itemReq.barcodeScanned())
                    .productName(itemReq.productName().trim())
                    .unitType(itemReq.unitType().trim().toUpperCase())
                    .quantity(itemReq.quantity())
                    .conversionFactor(itemReq.conversionFactor() != null ? itemReq.conversionFactor() : BigDecimal.ONE)
                    .unitPrice(itemReq.unitPrice())
                    .discountAmount(discount)
                    .taxAmount(lineTax)
                    .lineTotal(lineTotal)
                    .build();
            sale.addItem(item);

            totalGross = totalGross.add(lineTotal);
            totalNet = totalNet.add(lineNet);
            totalTax = totalTax.add(lineTax);
        }

        sale.setSubtotalNet(totalNet.setScale(2, RoundingMode.HALF_UP));
        sale.setTaxTotal(totalTax.setScale(2, RoundingMode.HALF_UP));
        sale.setTotalAmount(totalGross.setScale(2, RoundingMode.HALF_UP));

        Sale saved = saleRepository.save(sale);

        // 3. Emitir DTE (Boleta 39 o Factura 33) en dte-sii-service
        int dteType = saved.getSiiDteType() != null ? saved.getSiiDteType() : 39;
        if (dteType > 0) {
            List<DteSiiClient.EmitPayload.Line> dteLines = saved.getItems().stream()
                    .map(i -> new DteSiiClient.EmitPayload.Line(
                            i.getProductName(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                    .toList();
            DteSiiClient.EmitPayload payload = new DteSiiClient.EmitPayload(
                    saved.getId(),
                    dteType,
                    request.rutReceptor(),
                    request.razonSocialReceptor(),
                    saved.getSubtotalNet(),
                    saved.getTaxTotal(),
                    saved.getTotalAmount(),
                    dteLines
            );
            DteSiiClient.DteEmissionResult dte = dteSiiClient.emitDte(payload, principal.rawToken());
            if (dte != null) {
                saved.setSiiDteType(dte.dteType());
                saved.setSiiFolio(dte.folio());
                saved.setSiiTrackId(dte.siiTrackId());
                saved.setSiiStatus(dte.siiStatus());
                saved = saleRepository.save(saved);
            }
        } else {
            saved.setSiiStatus("NOT_APPLICABLE");
            saved = saleRepository.save(saved);
        }

        log.info("Venta registrada id={} saleNumber={} total={} dteType={} folio={} siiStatus={}",
                saved.getId(), saved.getSaleNumber(), saved.getTotalAmount(),
                saved.getSiiDteType(), saved.getSiiFolio(), saved.getSiiStatus());

        return toResponse(saved);
    }

    @Transactional
    public SaleResponse cancelSale(Long saleId, CancelSaleRequest request, JwtUserPrincipal principal) {
        Sale sale = saleRepository.findById(saleId)
                .orElseThrow(() -> new ResourceNotFoundException("Venta no encontrada con id: " + saleId));

        if (sale.getStatus() == SaleStatus.CANCELLED) {
            throw new IllegalStateException("La venta " + sale.getSaleNumber() + " ya se encuentra anulada");
        }

        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Anulación de venta " + sale.getSaleNumber();

        // 1. Emitir Nota de Crédito Electrónica (DTE 61) si la venta emitió DTE (Boleta 39 / Factura 33)
        if (sale.getSiiDteType() != null && sale.getSiiDteType() > 0 && sale.getSiiFolio() != null) {
            List<DteSiiClient.EmitPayload.Line> dteLines = sale.getItems().stream()
                    .map(i -> new DteSiiClient.EmitPayload.Line(
                            i.getProductName(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                    .toList();
            LocalDate originalDate = sale.getCreatedAt() != null
                    ? sale.getCreatedAt().toLocalDate()
                    : LocalDate.now(ZoneId.of("America/Santiago"));

            DteSiiClient.EmitPayload creditNotePayload = new DteSiiClient.EmitPayload(
                    sale.getId(),
                    61,
                    null,
                    null,
                    sale.getSubtotalNet(),
                    sale.getTaxTotal(),
                    sale.getTotalAmount(),
                    dteLines,
                    sale.getSiiDteType(),
                    sale.getSiiFolio(),
                    originalDate,
                    1,
                    reason
            );
            DteSiiClient.DteEmissionResult creditNote = dteSiiClient.emitDte(creditNotePayload, principal.rawToken());
            if (creditNote != null) {
                sale.setCreditNoteFolio(creditNote.folio());
                sale.setCreditNoteTrackId(creditNote.siiTrackId());
                sale.setCreditNoteStatus(creditNote.siiStatus());
            }
        }

        // 2. Reponer stock en inventory-service
        if (!sale.getItems().isEmpty()) {
            List<InventoryClient.StockItem> itemsToRestore = sale.getItems().stream()
                    .map(i -> new InventoryClient.StockItem(
                            i.getProductId(),
                            i.getQuantity(),
                            i.getConversionFactor() != null ? i.getConversionFactor() : BigDecimal.ONE
                    ))
                    .toList();
            inventoryClient.restoreStock(itemsToRestore, principal.rawToken());
        }

        // 3. Registrar anulación en sales-service
        sale.setStatus(SaleStatus.CANCELLED);
        sale.setCancelledAt(OffsetDateTime.now());
        sale.setCancelledBy(principal.userId());
        sale.setCancellationReason(reason);

        Sale saved = saleRepository.save(sale);
        log.info("Venta anulada id={} saleNumber={} creditNoteFolio={} cancelledBy={}",
                saved.getId(), saved.getSaleNumber(), saved.getCreditNoteFolio(), saved.getCancelledBy());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SaleResponse> findAll() {
        return saleRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SaleResponse> findByUser(Long userId) {
        return saleRepository.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public SaleResponse findById(Long id) {
        Sale sale = saleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venta no encontrada con id: " + id));
        return toResponse(sale);
    }

    @Transactional(readOnly = true)
    public DailySalesSummaryResponse getDailySummary() {
        OffsetDateTime startOfDay = LocalDate.now(ZoneId.of("America/Santiago"))
                .atStartOfDay(ZoneId.of("America/Santiago"))
                .toOffsetDateTime();
        List<Sale> todaySales = saleRepository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(startOfDay)
                .stream()
                .filter(s -> s.getStatus() != SaleStatus.CANCELLED)
                .toList();

        BigDecimal net = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        BigDecimal gross = BigDecimal.ZERO;
        Map<String, BigDecimal> byPayment = new LinkedHashMap<>();

        for (Sale s : todaySales) {
            net = net.add(s.getSubtotalNet());
            tax = tax.add(s.getTaxTotal());
            gross = gross.add(s.getTotalAmount());
            String method = s.getPaymentMethod().name();
            byPayment.merge(method, s.getTotalAmount(), BigDecimal::add);
        }

        return new DailySalesSummaryResponse(
                todaySales.size(),
                net.setScale(2, RoundingMode.HALF_UP),
                tax.setScale(2, RoundingMode.HALF_UP),
                gross.setScale(2, RoundingMode.HALF_UP),
                byPayment
        );
    }

    private String generateSaleNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "VTA-" + datePart + "-" + randomPart;
    }

    private String generateJunaebVoucherCode() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "JUN-" + datePart + "-" + randomPart;
    }

    private SaleResponse toResponse(Sale sale) {
        List<SaleResponse.ItemResponse> items = sale.getItems().stream()
                .map(i -> new SaleResponse.ItemResponse(
                        i.getId(), i.getProductId(), i.getBarcodeScanned(), i.getProductName(),
                        i.getUnitType(), i.getQuantity(), i.getConversionFactor(),
                        i.getUnitPrice(), i.getDiscountAmount(), i.getTaxAmount(), i.getLineTotal()
                ))
                .toList();

        return new SaleResponse(
                sale.getId(),
                sale.getCashShiftId(),
                sale.getUserId(),
                sale.getSaleNumber(),
                sale.getSubtotalNet(),
                sale.getTaxTotal(),
                sale.getTotalAmount(),
                sale.getPaymentMethod(),
                sale.getSiiDteType(),
                sale.getSiiFolio(),
                sale.getSiiTrackId(),
                sale.getSiiStatus(),
                sale.getStatus() != null ? sale.getStatus() : SaleStatus.COMPLETED,
                sale.getCancelledAt(),
                sale.getCancelledBy(),
                sale.getCancellationReason(),
                sale.getCreditNoteFolio(),
                sale.getCreditNoteTrackId(),
                sale.getCreditNoteStatus(),
                sale.getJunaebVoucherCode(),
                sale.getJunaebProvider(),
                sale.getJunaebBeneficiaryRut(),
                sale.getJunaebCardLast4(),
                sale.getCreatedAt(),
                items
        );
    }
}
