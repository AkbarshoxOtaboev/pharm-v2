package uz.uwon.pharm.inventory;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class InventoryCountItem {
    private Long lineId;
    private BigDecimal quantity;
    private String reason;
}
