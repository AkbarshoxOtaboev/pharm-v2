package uz.uwon.pharm.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryLineRepository extends JpaRepository<InventoryLine, Long> {
    List<InventoryLine> findBySessionIdOrderByIdAsc(Long sessionId);
}
