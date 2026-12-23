package uz.uwon.pharm.courier;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uz.uwon.pharm.users.CourierStatsDto;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class CourierDashboardResponse {
    private Long totalOrders;
    private Long shippedCount;
    private Long deliveredCount;
    private Long canceledCount;
    private Long pendingCount;
    /** Cash value of this month's delivered orders, including money already handed over. */
    private BigDecimal cashTotal;
    /** Money still on the courier, all time. */
    private BigDecimal cashOnHand;
    private Long todayDelivered;
    private BigDecimal todayCash;

    public static CourierDashboardResponse from(CourierStatsDto stats, BigDecimal cashOnHand,
                                                Long todayDelivered, BigDecimal todayCash) {
        if (stats == null) {
            return new CourierDashboardResponse(0L, 0L, 0L, 0L, 0L, BigDecimal.ZERO,
                    cashOnHand, todayDelivered, todayCash);
        }
        return new CourierDashboardResponse(
                nvl(stats.getTotalOrders()),
                nvl(stats.getShippedCount()),
                nvl(stats.getDeliveredCount()),
                nvl(stats.getCanceledCount()),
                nvl(stats.getPendingCount()),
                stats.getCashTotal() != null ? stats.getCashTotal() : BigDecimal.ZERO,
                cashOnHand,
                todayDelivered,
                todayCash
        );
    }

    private static Long nvl(Long value) {
        return value != null ? value : 0L;
    }
}
