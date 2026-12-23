package uz.uwon.pharm.courier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import uz.uwon.pharm.courierStock.CourierStockResponse;
import uz.uwon.pharm.courierStock.CourierStockService;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("dev")
class CourierStockTotalTest {

    @Autowired
    private CourierStockService courierStockService;

    @Test
    void courierSeesFreePlusReservedAsTotal() {
        List<CourierStockResponse> items = courierStockService.courierStocks(4L);
        assertFalse(items.isEmpty());
        boolean sawReserved = false;
        for (CourierStockResponse item : items) {
            BigDecimal free = item.getQuantity() != null ? item.getQuantity() : BigDecimal.ZERO;
            BigDecimal reserved = item.getInOrders() != null ? item.getInOrders() : BigDecimal.ZERO;
            BigDecimal total = item.getTotalQuantity() != null ? item.getTotalQuantity() : BigDecimal.ZERO;
            assertTrue(total.compareTo(free.add(reserved)) == 0,
                    item.getProductName() + " total " + total + " != " + free + " + " + reserved);
            if (reserved.compareTo(BigDecimal.ZERO) > 0) {
                sawReserved = true;
                assertTrue(total.compareTo(free) > 0);
            }
        }
        assertTrue(sawReserved, "Courier 4 should have reserved items in active orders");
    }
}
