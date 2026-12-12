package cl.minimarket.pos.sales.repository;

import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.Sale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    List<Sale> findAllByOrderByCreatedAtDesc();

    List<Sale> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Sale> findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(OffsetDateTime since);

    @Query("""
            SELECT COALESCE(SUM(s.totalAmount), 0)
            FROM Sale s
            WHERE s.cashShiftId = :shiftId
              AND s.paymentMethod = :method
              AND s.status = cl.minimarket.pos.sales.model.SaleStatus.COMPLETED
            """)
    BigDecimal sumTotalByShiftAndPaymentMethod(
            @Param("shiftId") Long shiftId,
            @Param("method") PaymentMethod method
    );
}
