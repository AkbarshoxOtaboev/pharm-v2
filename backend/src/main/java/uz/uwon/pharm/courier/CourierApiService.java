package uz.uwon.pharm.courier;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import uz.uwon.pharm.cashRegister.CashRegisterResponse;
import uz.uwon.pharm.cashRegister.CashRegisterService;
import uz.uwon.pharm.courierStock.CourierStockResponse;
import uz.uwon.pharm.courierStock.CourierStockService;
import uz.uwon.pharm.exceptions.BadRequestException;
import uz.uwon.pharm.exceptions.NotFoundException;
import uz.uwon.pharm.order.OrderDetailResponse;
import uz.uwon.pharm.order.OrderService;
import uz.uwon.pharm.order.OrderStatus;
import uz.uwon.pharm.productSaleLog.SaleLogService;
import uz.uwon.pharm.users.Role;
import uz.uwon.pharm.users.UserResponse;
import uz.uwon.pharm.users.UserService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CourierApiService {

    private final UserService userService;
    private final OrderService orderService;
    private final CourierStockService courierStockService;
    private final CashRegisterService cashRegisterService;
    private final SaleLogService saleLogService;

    public CourierDashboardResponse dashboard() {
        Long courierId = currentCourier().getId();
        LocalDate today = LocalDate.now();
        return CourierDashboardResponse.from(
                userService.getCourierStatsDto(courierId, null, null),
                cashRegisterService.periodCash(courierId, null, null).getOnCourierSum(),
                saleLogService.countDeliveredSince(courierId, today),
                cashRegisterService.collectedSince(courierId, today)
        );
    }

    public Long pendingCount() {
        return orderService.pendingOrderCount(currentCourier().getId());
    }

    @Transactional(readOnly = true)
    public List<OrderDetailResponse> orders(OrderStatus status, LocalDate start, LocalDate end) {
        UserResponse courier = currentCourier();
        OrderStatus filter = status != null ? status : OrderStatus.SHIPPED;
        if (start != null || end != null) {
            LocalDateTime from = (start != null ? start : LocalDate.now().minusMonths(1).withDayOfMonth(1)).atStartOfDay();
            LocalDateTime to = (end != null ? end.plusDays(1) : LocalDate.now().plusDays(1)).atStartOfDay();
            return orderService.findOrdersByUserAndStatus(courier.getId(), filter, from, to);
        }
        return orderService.fetchOrdersByCourierAndStatus(courier.getId(), filter);
    }

    @Transactional(readOnly = true)
    public OrderDetailResponse orderDetail(Long orderId) {
        return requireOwnOrder(orderId);
    }

    public String updateStatus(Long orderId, String status, String comment, MultipartFile file) {
        requireOwnOrder(orderId);
        if (status == null || status.isBlank()) {
            throw new BadRequestException("Status majburiy");
        }
        OrderStatus next;
        try {
            next = OrderStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Noto'g'ri status");
        }
        if (next == OrderStatus.DELIVERED && (file == null || file.isEmpty())) {
            throw new BadRequestException("Yetkazildi uchun rasm majburiy");
        }
        if ((next == OrderStatus.PENDING || next == OrderStatus.CANCELLED)
                && (comment == null || comment.isBlank())) {
            throw new BadRequestException("Kutilmoqda va Bekor qilindi uchun izoh majburiy");
        }
        orderService.setOrderStatusAndComment(orderId, next.name(), comment, file);
        return "Status update successfully";
    }

    @Transactional(readOnly = true)
    public List<CourierStockResponse> stock() {
        return courierStockService.courierStocks(currentCourier().getId()).stream()
                .filter(item -> {
                    BigDecimal total = item.getTotalQuantity() != null ? item.getTotalQuantity() : BigDecimal.ZERO;
                    return total.compareTo(BigDecimal.ZERO) > 0;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CashRegisterResponse> cash(String dateFrom, String dateTo) {
        return cashRegisterService.findCashRegistersByCourierId(currentCourier().getId(), dateFrom, dateTo);
    }

    private OrderDetailResponse requireOwnOrder(Long orderId) {
        UserResponse courier = currentCourier();
        OrderDetailResponse detail = orderService.orderDetailResponses(orderId);
        if (detail.getCourier() == null || !courier.getId().equals(detail.getCourier().getId())) {
            throw new NotFoundException("Buyurtma topilmadi");
        }
        return detail;
    }

    private UserResponse currentCourier() {
        UserResponse user = userService.getCurrentUser();
        if (user.getRole() != Role.COURIER) {
            throw new BadRequestException("Faqat kuryer uchun");
        }
        return user;
    }
}
