package uz.uwon.pharm.inventory;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class InventoryCountRequest {
    private List<InventoryCountItem> items;
}
