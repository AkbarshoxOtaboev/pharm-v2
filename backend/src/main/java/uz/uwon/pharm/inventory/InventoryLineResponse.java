package uz.uwon.pharm.inventory;

import lombok.Builder;
import lombok.Getter;
import uz.uwon.pharm.product.UnitType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class InventoryLineResponse {
    private Long id;
    private InventoryLocation location;
    private Long courierId;
    private String courierName;
    private Long productId;
    private String productName;
    private UnitType unitType;
    private BigDecimal systemQty;
    private BigDecimal reservedQty;
    private BigDecimal freeQty;
    private BigDecimal countedQty;
    private BigDecimal recountQty;
    private BigDecimal finalQty;
    private BigDecimal variance;
    private BigDecimal unitPrice;
    private BigDecimal varianceAmount;
    private String reason;
    private LocalDateTime countedAt;
    private boolean mismatch;
}
