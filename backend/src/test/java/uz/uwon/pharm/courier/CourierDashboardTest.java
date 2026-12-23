package uz.uwon.pharm.courier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uz.uwon.pharm.cashRegister.CashRegisterService;
import uz.uwon.pharm.cashRegister.CourierPeriodCashResponse;
import uz.uwon.pharm.productSaleLog.SaleLogService;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("dev")
@Transactional(readOnly = true)
class CourierDashboardTest {

    private static final Long COURIER_ID = 4L;

    @Autowired
    private CashRegisterService cashRegisterService;
    @Autowired
    private SaleLogService saleLogService;

    @Test
    void cashOnHandIsCollectedMinusHandedOver() {
        CourierPeriodCashResponse cash = cashRegisterService.periodCash(COURIER_ID, null, null);
        assertEquals(0, cash.getCollectedSum().subtract(cash.getHandedSum()).compareTo(cash.getOnCourierSum()));
    }

    @Test
    void todayIsPartOfTheWholeHistory() {
        LocalDate today = LocalDate.now();
        LocalDate longAgo = today.minusYears(5);
        BigDecimal todayCash = cashRegisterService.collectedSince(COURIER_ID, today);
        long todayDelivered = saleLogService.countDeliveredSince(COURIER_ID, today);

        assertTrue(todayCash.signum() >= 0);
        assertTrue(todayCash.compareTo(cashRegisterService.collectedSince(COURIER_ID, longAgo)) <= 0);
        assertTrue(todayDelivered <= saleLogService.countDeliveredSince(COURIER_ID, longAgo));
        assertEquals(0L, saleLogService.countDeliveredSince(COURIER_ID, today.plusDays(1)));
    }
}
