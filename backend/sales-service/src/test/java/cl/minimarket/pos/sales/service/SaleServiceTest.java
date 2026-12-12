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
}
