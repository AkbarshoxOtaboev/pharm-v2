package uz.uwon.pharm.courier;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import uz.uwon.pharm.cashRegister.CashRegisterResponse;
import uz.uwon.pharm.common.ApiResponse;
import uz.uwon.pharm.courierStock.CourierStockResponse;
import uz.uwon.pharm.order.OrderDetailResponse;
import uz.uwon.pharm.order.OrderStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/courier")
@RequiredArgsConstructor
@Tag(name = "Courier mobile API")
public class CourierApiController {

    private final CourierApiService courierApiService;

    @GetMapping("/dashboard")
    public ApiResponse<CourierDashboardResponse> dashboard() {
        return ApiResponse.ok(courierApiService.dashboard());
    }

    @GetMapping("/pending-count")
    public ApiResponse<Map<String, Long>> pendingCount() {
        return ApiResponse.ok(Map.of("count", courierApiService.pendingCount()));
    }

    @GetMapping("/orders")
    public ApiResponse<List<OrderDetailResponse>> orders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        return ApiResponse.ok(courierApiService.orders(status, start, end));
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderDetailResponse> orderDetail(@PathVariable Long orderId) {
        return ApiResponse.ok(courierApiService.orderDetail(orderId));
    }

    @PostMapping("/orders/{orderId}/status")
    public ApiResponse<String> updateStatus(
            @PathVariable Long orderId,
            @RequestParam String status,
            @RequestParam(required = false) String comment,
            @RequestParam(required = false) MultipartFile file
    ) {
        return ApiResponse.ok(courierApiService.updateStatus(orderId, status, comment, file));
    }

    @GetMapping("/stock")
    public ApiResponse<List<CourierStockResponse>> stock() {
        return ApiResponse.ok(courierApiService.stock());
    }

    @GetMapping("/cash")
    public ApiResponse<List<CashRegisterResponse>> cash(
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo
    ) {
        return ApiResponse.ok(courierApiService.cash(dateFrom, dateTo));
    }
}
