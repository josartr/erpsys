package cl.minimarket.pos.sales.repository;

import cl.minimarket.pos.sales.model.CashShift;
import cl.minimarket.pos.sales.model.ShiftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CashShiftRepository extends JpaRepository<CashShift, Long> {

    Optional<CashShift> findFirstByUserIdAndStatusOrderByOpenedAtDesc(Long userId, ShiftStatus status);

    boolean existsByCashRegisterIdAndStatus(Long cashRegisterId, ShiftStatus status);
}
