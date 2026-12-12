package cl.minimarket.pos.sales.service;

import cl.minimarket.pos.sales.dto.CashShiftResponse;
import cl.minimarket.pos.sales.dto.CloseShiftRequest;
import cl.minimarket.pos.sales.dto.OpenShiftRequest;
import cl.minimarket.pos.sales.model.CashRegister;
import cl.minimarket.pos.sales.model.CashShift;
import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.ShiftStatus;
import cl.minimarket.pos.sales.repository.CashRegisterRepository;
import cl.minimarket.pos.sales.repository.CashShiftRepository;
import cl.minimarket.pos.sales.repository.SaleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShiftServiceTest {

    @Mock
    private CashRegisterRepository cashRegisterRepository;

    @Mock
    private CashShiftRepository cashShiftRepository;

    @Mock
    private SaleRepository saleRepository;

    @InjectMocks
    private ShiftService shiftService;

    @Test
    void openShift_createsOpenShiftWhenRegisterFree() {
        CashRegister reg = CashRegister.builder().id(1L).code("CAJA-01").name("Caja Principal").isActive(true).build();
        when(cashRegisterRepository.findById(1L)).thenReturn(Optional.of(reg));
        when(cashShiftRepository.existsByCashRegisterIdAndStatus(1L, ShiftStatus.OPEN)).thenReturn(false);
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> {
            CashShift s = inv.getArgument(0);
            s.setId(7L);
            return s;
        });

        CashShiftResponse resp = shiftService.openShift(new OpenShiftRequest(1L, new BigDecimal("50000.00")), 2L);

        assertThat(resp.id()).isEqualTo(7L);
        assertThat(resp.status()).isEqualTo(ShiftStatus.OPEN);
        assertThat(resp.openingAmount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void openShift_throwsWhenRegisterAlreadyHasOpenShift() {
        CashRegister reg = CashRegister.builder().id(1L).code("CAJA-01").isActive(true).build();
        when(cashRegisterRepository.findById(1L)).thenReturn(Optional.of(reg));
        when(cashShiftRepository.existsByCashRegisterIdAndStatus(1L, ShiftStatus.OPEN)).thenReturn(true);

        assertThatThrownBy(() -> shiftService.openShift(new OpenShiftRequest(1L, BigDecimal.ZERO), 2L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void closeShift_calculatesExpectedCashAmount() {
        CashRegister reg = CashRegister.builder().id(1L).code("CAJA-01").build();
        CashShift shift = CashShift.builder()
                .id(7L).cashRegister(reg).userId(2L)
                .openingAmount(new BigDecimal("50000.00")).status(ShiftStatus.OPEN).build();

        when(cashShiftRepository.findById(7L)).thenReturn(Optional.of(shift));
        when(saleRepository.sumTotalByShiftAndPaymentMethod(7L, PaymentMethod.CASH)).thenReturn(new BigDecimal("35000.00"));
        when(cashShiftRepository.save(any(CashShift.class))).thenAnswer(inv -> inv.getArgument(0));

        CashShiftResponse closed = shiftService.closeShift(7L, new CloseShiftRequest(new BigDecimal("85000.00")));

        assertThat(closed.status()).isEqualTo(ShiftStatus.CLOSED);
        assertThat(closed.expectedAmount()).isEqualByComparingTo("85000.00");
        assertThat(closed.closingAmount()).isEqualByComparingTo("85000.00");
    }
}
