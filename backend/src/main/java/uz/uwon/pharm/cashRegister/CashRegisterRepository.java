package uz.uwon.pharm.cashRegister;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uz.uwon.pharm.users.User;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface CashRegisterRepository extends JpaRepository<CashRegister, Long>,
        JpaSpecificationExecutor<CashRegister> {
    List<CashRegister> findByCourierAndCreatedAtBetweenOrderByIdDesc(
            User courier,
            LocalDateTime from,
            LocalDateTime to
    );

    List<CashRegister> findByCourierIdAndRegisterStatus(Long courierId, CashRegisterStatus registerStatus);

    /** Courier money that can be handed over: active entries whose order has really been delivered. */
    @Query("""
    SELECT c FROM CashRegister c
    WHERE c.courier.id = :courierId
      AND c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_COURIER
      AND c.status = uz.uwon.pharm.utils.Status.ACTIVE
      AND EXISTS (SELECT 1 FROM uz.uwon.pharm.order.Order ord
                  WHERE ord.id = c.orderId
                    AND ord.orderStatus = uz.uwon.pharm.order.OrderStatus.DELIVERED)
""")
    List<CashRegister> findHandableByCourier(@Param("courierId") Long courierId);

    @Query("""
    SELECT COUNT(ord) > 0 FROM uz.uwon.pharm.order.Order ord
    WHERE ord.id = :orderId
      AND ord.orderStatus = uz.uwon.pharm.order.OrderStatus.DELIVERED
""")
    boolean isOrderDelivered(@Param("orderId") Long orderId);

    @Query(value = """
    SELECT 
        DATE(c.date_time) AS date,
        SUM(c.order_total_sum) AS total,
        COUNT(*) AS ordersCount
    FROM cash_registers c
    WHERE (CAST(:from AS date) IS NULL OR DATE(c.date_time) >= CAST(:from AS date))
      AND (CAST(:to AS date) IS NULL OR DATE(c.date_time) <= CAST(:to AS date))
      AND c.register_status = 'ON_ADMIN'
      AND c.status = 'ACTIVE'
    GROUP BY DATE(c.date_time)
    ORDER BY DATE(c.date_time)
""", nativeQuery = true)
    List<DailyCashDTO> getDailyCash(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );

    @Query(value = """
    SELECT
        DATE(c.date_time) AS date,
        SUM(c.order_total_sum) AS total,
        COUNT(*) AS ordersCount
    FROM cash_registers c
    WHERE c.date_time >= :from AND c.date_time < :to
      AND c.register_status = 'ON_ADMIN'
      AND c.status = 'ACTIVE'
    GROUP BY DATE(c.date_time)
    ORDER BY DATE(c.date_time) DESC
""", countQuery = """
    SELECT COUNT(DISTINCT DATE(c.date_time))
    FROM cash_registers c
    WHERE c.date_time >= :from AND c.date_time < :to
      AND c.register_status = 'ON_ADMIN'
      AND c.status = 'ACTIVE'
""", nativeQuery = true)
    Page<DailyCashDTO> dailyCashPage(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable
    );

    @Query("""
    SELECT COALESCE(SUM(o.orderTotalSum), 0)
    FROM CashRegister o
    WHERE o.courier = :courier
      AND o.registerStatus = 'ON_COURIER'
      AND o.createdAt BETWEEN :from AND :to
      AND EXISTS (SELECT 1 FROM uz.uwon.pharm.order.Order ord
                  WHERE ord.id = o.orderId
                    AND ord.orderStatus = uz.uwon.pharm.order.OrderStatus.DELIVERED)
""")
    BigDecimal totalCourierCash(@Param("courier") User courier,
                                @Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to);

    /** Cash the courier has collected since the given moment; an entry is created on delivery. */
    @Query("""
    SELECT COALESCE(SUM(c.orderTotalSum), 0) FROM CashRegister c
    WHERE c.courier.id = :courierId
      AND c.status = uz.uwon.pharm.utils.Status.ACTIVE
      AND c.createdAt >= :from
""")
    BigDecimal collectedSince(@Param("courierId") Long courierId, @Param("from") LocalDateTime from);

    /** Per-courier balance: money still on the courier (all time) and money handed over within [from, to). */
    @Query("""
    SELECT c.courier.id AS courierId,
           c.courier.fullName AS courierName,
           COALESCE(SUM(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_COURIER
                             THEN c.orderTotalSum ELSE 0 END), 0) AS onCourierSum,
           SUM(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_COURIER
                    THEN 1 ELSE 0 END) AS onCourierCount,
           MIN(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_COURIER
                    THEN c.createdAt END) AS oldestOnCourierAt,
           COALESCE(SUM(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_ADMIN
                                  AND c.dateTime >= :from AND c.dateTime < :to
                             THEN c.orderTotalSum ELSE 0 END), 0) AS handedSum,
           SUM(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_ADMIN
                         AND c.dateTime >= :from AND c.dateTime < :to
                    THEN 1 ELSE 0 END) AS handedCount,
           MAX(CASE WHEN c.registerStatus = uz.uwon.pharm.cashRegister.CashRegisterStatus.ON_ADMIN
                    THEN c.dateTime END) AS lastHandedAt
    FROM CashRegister c
    WHERE c.status = uz.uwon.pharm.utils.Status.ACTIVE
      AND EXISTS (SELECT 1 FROM uz.uwon.pharm.order.Order ord
                  WHERE ord.id = c.orderId
                    AND ord.orderStatus = uz.uwon.pharm.order.OrderStatus.DELIVERED)
    GROUP BY c.courier.id, c.courier.fullName
""")
    List<CourierCashView> courierBalances(@Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to);

    /**
     * Davrdagi yetkazilgan buyurtmalar bo'yicha pul:
     * collected = handed + onCourier (har doim).
     * Buyurtma yaratilgan sana (orders.created_at) bo'yicha filtr — statistika kartalari bilan mos.
     */
    @Query(value = """
            SELECT
                COALESCE(SUM(c.order_total_sum), 0) AS collectedSum,
                COALESCE(SUM(CASE WHEN c.register_status = 'ON_ADMIN'
                                  THEN c.order_total_sum ELSE 0 END), 0) AS handedSum,
                COALESCE(SUM(CASE WHEN c.register_status = 'ON_COURIER'
                                  THEN c.order_total_sum ELSE 0 END), 0) AS onCourierSum
            FROM cash_registers c
            JOIN orders o ON o.id = c.order_id
            WHERE c.courier_id = :courierId
              AND c.status = 'ACTIVE'
              AND o.order_status = 'DELIVERED'
              AND o.created_at >= :from
              AND o.created_at < :to
            """, nativeQuery = true)
    CourierPeriodCashView periodCashByCourier(
            @Param("courierId") Long courierId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );
}
