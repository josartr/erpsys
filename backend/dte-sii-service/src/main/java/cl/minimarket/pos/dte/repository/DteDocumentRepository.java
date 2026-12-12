package cl.minimarket.pos.dte.repository;

import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DteDocumentRepository extends JpaRepository<DteDocument, Long> {

    Optional<DteDocument> findFirstBySaleIdOrderByEmittedAtAsc(Long saleId);

    List<DteDocument> findAllBySaleIdOrderByEmittedAtAsc(Long saleId);

    Optional<DteDocument> findByDteTypeAndFolio(Integer dteType, Long folio);

    boolean existsByDteTypeAndRefDteTypeAndRefFolioAndRefCodRef(
            Integer dteType, Integer refDteType, Long refFolio, Integer refCodRef
    );

    List<DteDocument> findAllByOrderByEmittedAtDesc();

    List<DteDocument> findByDteTypeOrderByEmittedAtDesc(Integer dteType);

    List<DteDocument> findBySiiStatusOrderByEmittedAtDesc(DteStatus status);
}
