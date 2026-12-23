package uz.uwon.pharm.inventory;

import jakarta.persistence.*;
import lombok.*;
import uz.uwon.pharm.product.UnitType;
import uz.uwon.pharm.users.User;
import uz.uwon.pharm.utils.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = TableName.INVENTORY_LINES)
public class InventoryLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id")
    private InventorySession session;

    @Enumerated(EnumType.STRING)
    private InventoryLocation location;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "courier_id")
    private User courier;

    private Long productId;
    private String productName;

    @Enumerated(EnumType.STRING)
    private UnitType unitType;

    private BigDecimal systemQty;
    private BigDecimal reservedQty;
    private BigDecimal countedQty;
    private BigDecimal recountQty;
    private String reason;
    private LocalDateTime countedAt;
}
