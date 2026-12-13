package cl.minimarket.pos.sales.service;

import cl.minimarket.pos.sales.client.DteSiiClient;
import cl.minimarket.pos.sales.client.InventoryClient;
import cl.minimarket.pos.sales.dto.CreateSaleRequest;
import cl.minimarket.pos.sales.dto.SaleResponse;
import cl.minimarket.pos.sales.model.CashShift;
import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.Sale;
import cl.minimarket.pos.sales.model.ShiftStatus;
import cl.minimarket.pos.sales.repository.CashShiftRepository;
import cl.minimarket.pos.sales.repository.SaleRepository;
import cl.minimarket.pos.sales.security.JwtUserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {

    @Mock
    private SaleRepository saleRepository;

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private DteSiiClient dteSiiClient;

    @InjectMocks
    private SaleService saleService;

    @Test
    void createSale_deductsInventoryAndEmitsBoleta39() {
        CashShift shift = CashShift.builder().id(1L).status(ShiftStatus.OPEN).build();
        JwtUserPrincipal principal = new JwtUserPrincipal(2L, "cajero1@minimarket.cl", "CASHIER", "jwt-tok");

        when(cashShiftRepository.findById(1L)).thenReturn(Optional.of(shift));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            if (s.getId() == null) s.setId(100L);
            return s;
        });
        when(dteSiiClient.emitDte(any(), eq("jwt-tok")))
                .thenReturn(new DteSiiClient.DteEmissionResult(5L, 39, 1L, "SII-MOCK-39-1", "ACCEPTED"));

        CreateSaleRequest request = new CreateSaleRequest(
                1L, PaymentMethod.CASH, 39, null, null,
                List.of(new CreateSaleRequest.ItemRequest(
                        1L, "7801610001066", "Bebida Cola Pack 6", "UNIT",
                        BigDecimal.ONE, new BigDecimal("6.000"), new BigDecimal("5400.00"), BigDecimal.ZERO
                ))
        );

        SaleResponse response = saleService.createSale(request, principal);

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.totalAmount()).isEqualByComparingTo("5400.00");
        assertThat(response.siiDteType()).isEqualTo(39);
        assertThat(response.siiFolio()).isEqualTo(1L);
        assertThat(response.siiStatus()).isEqualTo("ACCEPTED");
        verify(inventoryClient).deductStock(any(), eq("jwt-tok"));
    }

    @Test
    void createSale_rejectsClosedShift() {
        CashShift closedShift = CashShift.builder().id(1L).status(ShiftStatus.CLOSED).build();
        JwtUserPrincipal principal = new JwtUserPrincipal(2L, "cajero1@minimarket.cl", "CASHIER", "jwt-tok");
        when(cashShiftRepository.findById(1L)).thenReturn(Optional.of(closedShift));

        CreateSaleRequest request = new CreateSaleRequest(
                1L, PaymentMethod.CASH, 39, null, null,
                List.of(new CreateSaleRequest.ItemRequest(1L, null, "Pan", "WEIGHT", BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("2190.00"), BigDecimal.ZERO))
        );

        assertThatThrownBy(() -> saleService.createSale(request, principal))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cancelSale_emitsCreditNote61AndRestoresStock() {
        cl.minimarket.pos.sales.model.SaleItem item = cl.minimarket.pos.sales.model.SaleItem.builder()
                .id(1L).productId(10L).productName("Bebida Cola Pack 6").unitType("UNIT")
                .quantity(BigDecimal.ONE).conversionFactor(new BigDecimal("6.000"))
                .unitPrice(new BigDecimal("5400.00")).lineTotal(new BigDecimal("5400.00"))
                .build();
        Sale sale = Sale.builder()
                .id(100L).cashShiftId(1L).userId(2L).saleNumber("VTA-20261212-AAA111")
                .subtotalNet(new BigDecimal("4537.82")).taxTotal(new BigDecimal("862.18"))
                .totalAmount(new BigDecimal("5400.00")).paymentMethod(PaymentMethod.CASH)
                .siiDteType(39).siiFolio(42L).siiTrackId("SII-MOCK-39-42").siiStatus("ACCEPTED")
                .status(cl.minimarket.pos.sales.model.SaleStatus.COMPLETED)
                .createdAt(java.time.OffsetDateTime.now())
                .build();
        sale.addItem(item);

        JwtUserPrincipal admin = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "admin-tok");
        when(saleRepository.findById(100L)).thenReturn(Optional.of(sale));
        when(dteSiiClient.emitDte(any(), eq("admin-tok")))
                .thenReturn(new DteSiiClient.DteEmissionResult(99L, 61, 1L, "SII-MOCK-61-1", "ACCEPTED"));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> inv.getArgument(0));

        SaleResponse response = saleService.cancelSale(
                100L, new cl.minimarket.pos.sales.dto.CancelSaleRequest("Error en caja"), admin
        );

        assertThat(response.status()).isEqualTo(cl.minimarket.pos.sales.model.SaleStatus.CANCELLED);
        assertThat(response.creditNoteFolio()).isEqualTo(1L);
        assertThat(response.creditNoteTrackId()).isEqualTo("SII-MOCK-61-1");
        assertThat(response.cancellationReason()).isEqualTo("Error en caja");
        assertThat(response.cancelledBy()).isEqualTo(1L);

        org.mockito.ArgumentCaptor<DteSiiClient.EmitPayload> dteCaptor =
                org.mockito.ArgumentCaptor.forClass(DteSiiClient.EmitPayload.class);
        verify(dteSiiClient).emitDte(dteCaptor.capture(), eq("admin-tok"));
        assertThat(dteCaptor.getValue().dteType()).isEqualTo(61);
        assertThat(dteCaptor.getValue().refDteType()).isEqualTo(39);
        assertThat(dteCaptor.getValue().refFolio()).isEqualTo(42L);
        assertThat(dteCaptor.getValue().refCodRef()).isEqualTo(1);

        verify(inventoryClient).restoreStock(any(), eq("admin-tok"));
    }

    @Test
    void cancelSale_rejectsAlreadyCancelledSale() {
        Sale cancelled = Sale.builder()
                .id(101L).saleNumber("VTA-20261212-BBB222")
                .status(cl.minimarket.pos.sales.model.SaleStatus.CANCELLED)
                .build();
        JwtUserPrincipal admin = new JwtUserPrincipal(1L, "admin@minimarket.cl", "ADMIN", "admin-tok");
        when(saleRepository.findById(101L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> saleService.cancelSale(101L, null, admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya se encuentra anulada");
    }

    @Test
    void getDailySummary_excludesCancelledSales() {
        Sale completed = Sale.builder()
                .id(1L).subtotalNet(new BigDecimal("840.34")).taxTotal(new BigDecimal("159.66"))
                .totalAmount(new BigDecimal("1000.00")).paymentMethod(PaymentMethod.CASH)
                .status(cl.minimarket.pos.sales.model.SaleStatus.COMPLETED).build();
        Sale cancelled = Sale.builder()
                .id(2L).subtotalNet(new BigDecimal("4201.68")).taxTotal(new BigDecimal("798.32"))
                .totalAmount(new BigDecimal("5000.00")).paymentMethod(PaymentMethod.CASH)
                .status(cl.minimarket.pos.sales.model.SaleStatus.CANCELLED).build();

        when(saleRepository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any()))
                .thenReturn(List.of(completed, cancelled));

        var summary = saleService.getDailySummary();
        assertThat(summary.totalSalesCount()).isEqualTo(1);
        assertThat(summary.totalGrossAmount()).isEqualByComparingTo("1000.00");
    }

    @Test
    void createSale_withJunaebGeneratesVoucherAndSkipsSiiWhenDteTypeZero() {
        CashShift shift = CashShift.builder().id(1L).status(ShiftStatus.OPEN).build();
        JwtUserPrincipal cashier = new JwtUserPrincipal(2L, "cajero1@minimarket.cl", "CASHIER", "jwt-tok");

        when(cashShiftRepository.findById(1L)).thenReturn(Optional.of(shift));
        when(saleRepository.save(any(Sale.class))).thenAnswer(inv -> {
            Sale s = inv.getArgument(0);
            if (s.getId() == null) s.setId(205L);
            return s;
        });

        CreateSaleRequest request = new CreateSaleRequest(
                1L, PaymentMethod.JUNAEB, 0, null, null,
                List.of(new CreateSaleRequest.ItemRequest(
                        2L, "101", "Pan Marraqueta", "WEIGHT",
                        new BigDecimal("1.500"), BigDecimal.ONE, new BigDecimal("2190.00"), BigDecimal.ZERO
                )),
                null, "pluxee", "20123456-7", "4321"
        );

        SaleResponse response = saleService.createSale(request, cashier);

        assertThat(response.id()).isEqualTo(205L);
        assertThat(response.paymentMethod()).isEqualTo(PaymentMethod.JUNAEB);
        assertThat(response.siiDteType()).isEqualTo(0);
        assertThat(response.siiStatus()).isEqualTo("NOT_APPLICABLE");
        assertThat(response.junaebVoucherCode()).startsWith("JUN-");
        assertThat(response.junaebProvider()).isEqualTo("PLUXEE");
        assertThat(response.junaebBeneficiaryRut()).isEqualTo("20123456-7");
        assertThat(response.junaebCardLast4()).isEqualTo("4321");
        verify(inventoryClient).deductStock(any(), eq("jwt-tok"));
        org.mockito.Mockito.verifyNoInteractions(dteSiiClient);
    }
}
