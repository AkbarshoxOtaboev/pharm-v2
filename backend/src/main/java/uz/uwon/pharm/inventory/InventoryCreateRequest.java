package uz.uwon.pharm.inventory;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InventoryCreateRequest {
    private InventoryScope scope;
    private Long courierId;
    private String comment;
}
