package cl.minimarket.pos.sales.repository;

import cl.minimarket.pos.sales.model.CashRegister;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CashRegisterRepository extends JpaRepository<CashRegister, Long> {
    List<CashRegister> findAllByIsActiveTrueOrderByCodeAsc();
}
