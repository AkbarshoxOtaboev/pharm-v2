package uz.uwon.pharm.inventory;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import uz.uwon.pharm.common.ApiResponse;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory")
public class InventoryApiController {

    private final InventoryService inventoryService;

    @GetMapping
    public ApiResponse<List<InventorySessionResponse>> list() {
        return ApiResponse.ok(inventoryService.list());
    }

    @PostMapping
    public ApiResponse<InventorySessionResponse> create(@RequestBody InventoryCreateRequest request) {
        return ApiResponse.ok(inventoryService.create(request));
    }

    @GetMapping("/{id}")
    public ApiResponse<InventorySessionResponse> get(@PathVariable Long id) {
        return ApiResponse.ok(inventoryService.get(id));
    }

    @PutMapping("/{id}/counts")
    public ApiResponse<InventorySessionResponse> counts(@PathVariable Long id,
                                                        @RequestBody InventoryCountRequest request) {
        return ApiResponse.ok(inventoryService.saveCounts(id, request, false));
    }

    @PostMapping("/{id}/submit")
    public ApiResponse<InventorySessionResponse> submit(@PathVariable Long id) {
        return ApiResponse.ok(inventoryService.submit(id, false));
    }

    @PutMapping("/{id}/recount")
    public ApiResponse<InventorySessionResponse> recount(@PathVariable Long id,
                                                         @RequestBody InventoryCountRequest request) {
        return ApiResponse.ok(inventoryService.saveRecount(id, request));
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<InventorySessionResponse> approve(@PathVariable Long id) {
        return ApiResponse.ok(inventoryService.approve(id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<InventorySessionResponse> cancel(@PathVariable Long id) {
        return ApiResponse.ok(inventoryService.cancel(id));
    }
}
