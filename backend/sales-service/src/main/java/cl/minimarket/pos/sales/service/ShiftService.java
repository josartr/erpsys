package cl.minimarket.pos.sales.service;

import cl.minimarket.pos.sales.dto.CashShiftResponse;
import cl.minimarket.pos.sales.dto.CloseShiftRequest;
import cl.minimarket.pos.sales.dto.OpenShiftRequest;
import cl.minimarket.pos.sales.exception.ResourceNotFoundException;
import cl.minimarket.pos.sales.model.CashRegister;
import cl.minimarket.pos.sales.model.CashShift;
import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.ShiftStatus;
import cl.minimarket.pos.sales.repository.CashRegisterRepository;
import cl.minimarket.pos.sales.repository.CashShiftRepository;
import cl.minimarket.pos.sales.repository.SaleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShiftService {

    private final CashRegisterRepository cashRegisterRepository;
    private final CashShiftRepository cashShiftRepository;
    private final SaleRepository saleRepository;

    @Transactional(readOnly = true)
    public List<CashRegister> listActiveRegisters() {
        return cashRegisterRepository.findAllByIsActiveTrueOrderByCodeAsc();
    }

    @Transactional
    public CashShiftResponse openShift(OpenShiftRequest request, Long userId) {
        CashRegister register = cashRegisterRepository.findById(request.cashRegisterId())
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Caja no encontrada o inactiva: " + request.cashRegisterId()));

        if (cashShiftRepository.existsByCashRegisterIdAndStatus(register.getId(), ShiftStatus.OPEN)) {
            throw new IllegalStateException("La caja " + register.getCode() + " ya tiene un turno abierto");
        }

        CashShift shift = CashShift.builder()
                .cashRegister(register)
                .userId(userId)
                .openingAmount(request.openingAmount() != null ? request.openingAmount() : BigDecimal.ZERO)
                .status(ShiftStatus.OPEN)
                .build();

        CashShift saved = cashShiftRepository.save(shift);
        log.info("Turno de caja abierto shiftId={} caja={} userId={} openingAmount={}",
                saved.getId(), register.getCode(), userId, saved.getOpeningAmount());
        return toResponse(saved);
    }

    @Transactional
    public CashShiftResponse closeShift(Long shiftId, CloseShiftRequest request) {
        CashShift shift = cashShiftRepository.findById(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Turno de caja no encontrado: " + shiftId));
        if (shift.getStatus() == ShiftStatus.CLOSED) {
            throw new IllegalStateException("El turno " + shiftId + " ya se encuentra cerrado");
        }

        BigDecimal cashSales = saleRepository.sumTotalByShiftAndPaymentMethod(shiftId, PaymentMethod.CASH);
        BigDecimal expected = shift.getOpeningAmount().add(cashSales != null ? cashSales : BigDecimal.ZERO);

        shift.setExpectedAmount(expected);
        shift.setClosingAmount(request.closingAmount());
        shift.setClosedAt(OffsetDateTime.now());
        shift.setStatus(ShiftStatus.CLOSED);

        CashShift saved = cashShiftRepository.save(shift);
        log.info("Turno de caja cerrado shiftId={} expected={} closing={}",
                saved.getId(), saved.getExpectedAmount(), saved.getClosingAmount());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CashShiftResponse getCurrentShift(Long userId) {
        CashShift shift = cashShiftRepository.findFirstByUserIdAndStatusOrderByOpenedAtDesc(userId, ShiftStatus.OPEN)
                .orElseThrow(() -> new ResourceNotFoundException("No tienes un turno de caja abierto actualmente"));
        return toResponse(shift);
    }

    private CashShiftResponse toResponse(CashShift shift) {
        return new CashShiftResponse(
                shift.getId(),
                shift.getCashRegister().getId(),
                shift.getCashRegister().getCode(),
                shift.getUserId(),
                shift.getOpenedAt(),
                shift.getClosedAt(),
                shift.getOpeningAmount(),
                shift.getExpectedAmount(),
                shift.getClosingAmount(),
                shift.getStatus()
        );
    }
}
