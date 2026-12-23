package uz.uwon.pharm.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventorySessionRepository extends JpaRepository<InventorySession, Long> {
    List<InventorySession> findAllByOrderByIdDesc();

    Optional<InventorySession> findFirstByStatusInOrderByIdDesc(Collection<InventoryStatus> statuses);

    boolean existsByStatusIn(Collection<InventoryStatus> statuses);
}
