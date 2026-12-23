package uz.uwon.pharm.productSaleLog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface SaleLogRepository extends JpaRepository<SaleLog, Long> {
    List<SaleLog> findAllByCreatedAtBetweenOrderByIdDesc(LocalDateTime start, LocalDateTime end);

    /** Orders the courier has delivered since the given moment; logs are written on delivery. */
    @Query("""
    SELECT COUNT(DISTINCT s.orderId) FROM SaleLog s
    WHERE s.createdAt >= :from
      AND EXISTS (SELECT 1 FROM uz.uwon.pharm.order.Order ord
                  WHERE ord.id = s.orderId
                    AND ord.user.id = :courierId
                    AND ord.orderStatus = uz.uwon.pharm.order.OrderStatus.DELIVERED)
""")
    long countDeliveredSince(@Param("courierId") Long courierId, @Param("from") LocalDateTime from);
}
