package uz.uwon.pharm.store;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import uz.uwon.pharm.product.UnitType;

import java.math.BigDecimal;

/** Per-product stock split: warehouse, couriers (free) and active orders (reserved). */
@Getter
@Setter
@AllArgsConstructor
public class StockReportResponse {
    private Long productId;
    private String productName;
    private UnitType unitType;
    /** Quantity in the warehouse. */
    private BigDecimal storeQuantity;
    /** Free quantity on all couriers (excludes items reserved by active orders). */
    private BigDecimal courierQuantity;
    /** Quantity reserved by active (not yet delivered) orders. */
    private BigDecimal ordersQuantity;
    /** storeQuantity + courierQuantity + ordersQuantity. */
    private BigDecimal totalQuantity;
}
