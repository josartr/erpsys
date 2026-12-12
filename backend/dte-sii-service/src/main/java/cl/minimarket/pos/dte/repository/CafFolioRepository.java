package cl.minimarket.pos.dte.repository;

import cl.minimarket.pos.dte.model.CafFolio;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CafFolioRepository extends JpaRepository<CafFolio, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM CafFolio c
            WHERE c.dteType = :dteType
              AND c.active = true
              AND c.currentFolio < c.rangeEnd
            ORDER BY c.rangeStart ASC
            """)
    List<CafFolio> findActiveForUpdate(@Param("dteType") Integer dteType);

    List<CafFolio> findAllByOrderByDteTypeAscRangeStartAsc();

    Optional<CafFolio> findFirstByDteTypeAndActiveTrueOrderByRangeStartAsc(Integer dteType);
}
