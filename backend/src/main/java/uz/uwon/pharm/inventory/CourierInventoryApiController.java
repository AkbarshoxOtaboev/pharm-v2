package uz.uwon.pharm.inventory;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import uz.uwon.pharm.common.ApiResponse;

@RestController
@RequestMapping("/api/v1/courier/inventory")
@RequiredArgsConstructor
@Tag(name = "Courier inventory")
public class CourierInventoryApiController {

    private final InventoryService inventoryService;

    @GetMapping
    public ApiResponse<InventorySessionResponse> current() {
        return ApiResponse.ok(inventoryService.currentForCourier());
    }

    @PutMapping("/counts")
    public ApiResponse<InventorySessionResponse> counts(@RequestBody InventoryCountRequest request) {
        InventorySessionResponse current = inventoryService.currentForCourier();
        return ApiResponse.ok(inventoryService.saveCounts(current.getId(), request, true));
    }

    @PostMapping("/submit")
    public ApiResponse<InventorySessionResponse> submit() {
        InventorySessionResponse current = inventoryService.currentForCourier();
        return ApiResponse.ok(inventoryService.submit(current.getId(), true));
    }
}
