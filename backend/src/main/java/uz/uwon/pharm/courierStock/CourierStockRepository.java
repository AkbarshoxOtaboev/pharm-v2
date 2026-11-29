package uz.uwon.pharm.courierStock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface CourierStockRepository extends JpaRepository<CourierStock, Long> {

    interface ProductTotalView {
        Long getProductId();
        String getProductName();
        BigDecimal getQuantity();
    }

    /** Free quantity per product summed over all couriers. */
    @Query("""
            SELECT cs.productId AS productId,
                   MAX(cs.productName) AS productName,
                   COALESCE(SUM(cs.quantity), 0) AS quantity
            FROM CourierStock cs
            GROUP BY cs.productId
            """)
    List<ProductTotalView> totalsByProduct();

    List<CourierStock> findCourierStockByCourierIdOrderByIdAsc(Long courierId);
    Optional<CourierStock> findByCourierIdAndProductId(Long courierId, Long productId);
    List<CourierStock> findByCourierIdAndProductNameContainingIgnoreCaseAndQuantityGreaterThan(
            Long courierId, String name, BigDecimal quantity
    );
    List<CourierStock> findAllByCourierIdAndProductIdIn(Long courierId, List<Long> productIds);
}
