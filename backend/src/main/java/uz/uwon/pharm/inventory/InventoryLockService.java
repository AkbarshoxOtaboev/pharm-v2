package uz.uwon.pharm.inventory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uz.uwon.pharm.exceptions.BadRequestException;

import java.util.EnumSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class InventoryLockService {

    private static final Set<InventoryStatus> OPEN = EnumSet.of(InventoryStatus.COUNTING, InventoryStatus.REVIEW);

    private final InventorySessionRepository sessionRepository;

    public void assertWarehouseOpen() {
        sessionRepository.findFirstByStatusInOrderByIdDesc(OPEN).ifPresent(session -> {
            if (session.getScope() == InventoryScope.WAREHOUSE || session.getScope() == InventoryScope.FULL) {
                throw new BadRequestException("Ombor inventarizatsiyasi ochiq. Avval sessiyani yoping.");
            }
        });
    }

    public void assertCourierOpen(Long courierId) {
        sessionRepository.findFirstByStatusInOrderByIdDesc(OPEN).ifPresent(session -> {
            if (session.getScope() == InventoryScope.FULL) {
                throw new BadRequestException("To'liq inventarizatsiya ochiq. Avval sessiyani yoping.");
            }
            if (session.getScope() == InventoryScope.COURIER
                    && session.getCourier() != null
                    && courierId != null
                    && courierId.equals(session.getCourier().getId())) {
                throw new BadRequestException("Bu kuryer inventarizatsiyasi ochiq. Avval sessiyani yoping.");
            }
        });
    }

    public void assertTransferAllowed(Long courierId) {
        assertWarehouseOpen();
        assertCourierOpen(courierId);
    }
}
