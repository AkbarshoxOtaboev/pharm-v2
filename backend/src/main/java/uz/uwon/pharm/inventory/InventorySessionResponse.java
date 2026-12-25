package uz.uwon.pharm.inventory;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class InventorySessionResponse {
    private Long id;
    private InventoryScope scope;
    private Long courierId;
    private String courierName;
    private InventoryStatus status;
    private String comment;
    private String createdByName;
    private String approvedByName;
    private LocalDateTime createdAt;
    private LocalDateTime snapshotAt;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime cancelledAt;
    private int lineCount;
    private int countedCount;
    private int mismatchCount;
    private BigDecimal shortageQty;
    private BigDecimal surplusQty;
    private BigDecimal shortageAmount;
    private BigDecimal surplusAmount;
    private boolean blind;
    private List<InventoryLineResponse> lines;
}
