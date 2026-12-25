package uz.uwon.pharm.order;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import uz.uwon.pharm.cashRegister.CashRegisterDTO;
import uz.uwon.pharm.cashRegister.CashRegisterService;
import uz.uwon.pharm.courierStock.CourierStock;
import uz.uwon.pharm.courierStock.CourierStockRepository;
import uz.uwon.pharm.customer.Customer;
import uz.uwon.pharm.customer.CustomerRepository;
import uz.uwon.pharm.exceptions.BadRequestException;
import uz.uwon.pharm.exceptions.NotFoundException;
import uz.uwon.pharm.inventory.InventoryLockService;
import uz.uwon.pharm.location.District;
import uz.uwon.pharm.location.LocationService;
import uz.uwon.pharm.location.Region;
import uz.uwon.pharm.orderDeliveridinfo.OrderDeliveredInfo;
import uz.uwon.pharm.orderDeliveridinfo.OrderDeliveredInfoRepository;
import uz.uwon.pharm.orderitem.OrderItem;
import uz.uwon.pharm.orderitem.OrderItemDTO;
import uz.uwon.pharm.orderitem.OrderItemResponse;
import uz.uwon.pharm.product.Product;
import uz.uwon.pharm.product.ProductRepository;
import uz.uwon.pharm.productSaleLog.SaleLogDTO;
import uz.uwon.pharm.productSaleLog.SaleLogService;
import uz.uwon.pharm.storage.StorageService;
import uz.uwon.pharm.users.*;
import uz.uwon.pharm.utils.PhoneFormatter;
import uz.uwon.pharm.utils.Status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class OrderServiceImplement implements OrderService {

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final OrderDeliveredInfoRepository orderDeliveredInfoRepository;
    private final CourierStockRepository courierStockRepository;
    private final CashRegisterService cashRegisterService;
    private final SaleLogService saleLogService;
    private final UserService userService;
    private final LocationService locationService;
    private final InventoryLockService inventoryLockService;

    @Override
    public void save(OrderDTO dto) {
        inventoryLockService.assertCourierOpen(dto.getCourierId());

        // =========================
        // 1. CUSTOMER
        // =========================
        Customer customer;

        if (dto.getCustomerId() == null) {
            String phone = PhoneFormatter.normalize(dto.getPhone());
            customer = customerRepository.findByPhone(phone).orElseGet(() -> {
                Customer created = new Customer();
                created.setFullName(dto.getFullName());
                created.setPhone(phone);
                return customerRepository.save(created);
            });
            if (customer.getStatus() != Status.ACTIVE) {
                customer.setStatus(Status.ACTIVE);
            }
        } else {
            customer = customerRepository.findByIdAndStatus(dto.getCustomerId(), Status.ACTIVE)
                    .orElseThrow(() -> new NotFoundException("Customer not found"));
        }

        // =========================
        // 2. ORDER ITEMS + STOCK CHECK
        // =========================
        BigDecimal totalSum = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        for (OrderItemDTO itemDTO : dto.getItems()) {

            Product product = productRepository
                    .findProductByIdAndStatus(itemDTO.getProductId(), Status.ACTIVE)
                    .orElseThrow(() -> new NotFoundException("Product not found"));

            CourierStock stock = courierStockRepository
                    .findByCourierIdAndProductId(dto.getCourierId(), itemDTO.getProductId())
                    .orElseThrow(() -> new NotFoundException("Courier stock not found"));

            BigDecimal quantity = itemDTO.getQuantity();
            BigDecimal availableQty = stock.getQuantity();
            BigDecimal priceCost = product.getPriceCost();

            // =========================
            // ❗ STOCK VALIDATION
            // =========================
            if (availableQty.compareTo(quantity) < 0) {
                throw new RuntimeException(
                        "Mahsulot yetarli emas. Product: " + product.getName()
                                + ", mavjud: " + availableQty
                                + ", kerak: " + quantity
                );
            }

            // =========================
            // ORDER ITEM
            // =========================
            OrderItem orderItem;

            if (!Boolean.TRUE.equals(itemDTO.getIsBonus())) {
                BigDecimal total = quantity.multiply(priceCost);
                totalSum = totalSum.add(total);

                orderItem = OrderItem.builder()
                        .product(product)
                        .price(priceCost)
                        .quantity(quantity)
                        .totalSum(total)
                        .isBonus(false)
                        .build();
            } else {
                orderItem = OrderItem.builder()
                        .product(product)
                        .price(priceCost)
                        .quantity(quantity)
                        .totalSum(BigDecimal.ZERO)
                        .isBonus(true)
                        .build();
            }

            orderItems.add(orderItem);

            // =========================
            // STOCK UPDATE
            // =========================
            changeStock(stock, quantity.negate());
        }

        // =========================
        // 3. ORDER
        // =========================
        User courier = userRepository.findById(dto.getCourierId())
                .orElseThrow(() -> new NotFoundException("Courier not found"));

        Order order = Order.builder()
                .customer(customer)
                .totalSum(totalSum)
                .address(dto.getAddress())
                .home(dto.getHome())
                .entrance(dto.getEntrance())
                .floor(dto.getFloor())
                .apartment(dto.getApartment())
                .user(courier)
                .paymentType(dto.getPaymentType())
                .orderStatus(OrderStatus.SHIPPED)
                .build();
        applyLocation(order, dto);

        // =========================
        // 4. LINK ITEMS
        // =========================
        for (OrderItem item : orderItems) {
            item.setOrder(order);
        }

        order.setOrderItems(orderItems);

        // =========================
        // 5. SAVE
        // =========================
        orderRepository.save(order);
    }

    @Override
    public List<OrderResponse> findAll() {
        return orderRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(this::mapToOrderResponse)
                .collect(Collectors.toList());
    }

    @Override
    public OrderDetailResponse orderDetailResponses(Long orderId) {
        Order order = orderRepository.findOrderById(orderId).orElseThrow(() -> new NotFoundException("Order not found with id"));
        return mapToDetailResponse(order);
    }

    @Override
    public OrderPageResponse<OrderResponse> getOrders(
            Long id,
            String phone,
            List<OrderStatus> statuses,
            LocalDate from,
            LocalDate to,
            int page,
            int size,
            List<Long> userIds,
            List<Long> regionIds,
            List<Long> districtIds,
            List<Long> categoryIds
    ) {

        Specification<Order> spec = OrderSpecification.filter(id, phone, statuses, from, to, userIds, regionIds, districtIds, categoryIds);

        // 🔒 exclude DELETED for VIEWER
        if (userService.getCurrentUser().getRole().equals(Role.VIEWER)) {
            spec = spec.and((root, query, cb) ->
                    cb.notEqual(root.get("orderStatus"), OrderStatus.DELETED));
        }

        Sort sort = Sort.by(Sort.Direction.DESC, "id");

        // 🔥 ALL case
        if (size == -1) {
            List<Order> orders = orderRepository.findAll(spec, sort);

            return new OrderPageResponse<>(
                    orders.stream().map(this::mapToOrderResponse).toList(),
                    1,
                    orders.size(),
                    0
            );
        }

        // 📄 Paginated case
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<Order> ordersPage = orderRepository.findAll(spec, pageable);

        return new OrderPageResponse<>(
                ordersPage.getContent().stream()
                        .map(this::mapToOrderResponse)
                        .toList(),
                ordersPage.getTotalPages(),
                ordersPage.getTotalElements(),
                ordersPage.getNumber()
        );
    }
    @Override
    public void updateStatus(Long id, String status) {
        updateStatus(id, status, null);
    }

    @Override
    public void updateStatus(Long id, String status, String comment) {

        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found"));
        if (order.getUser() != null) {
            inventoryLockService.assertCourierOpen(order.getUser().getId());
        }

        OrderStatus currentStatus = order.getOrderStatus();
        OrderStatus newStatus = OrderStatus.valueOf(status);

        if (EnumSet.of(
                OrderStatus.CANCELLED,
                OrderStatus.DELETED,
                OrderStatus.DELIVERED
        ).contains(currentStatus)) {

            log.error("Order already finished");
            return;
        }

        if (currentStatus == newStatus) {
            return;
        }

        List<OrderItem> items = order.getOrderItems();

        // 🔴 CANCELLED yoki DELETED
        if (newStatus == OrderStatus.CANCELLED || newStatus == OrderStatus.DELETED) {

            for (OrderItem item : items) {
                CourierStock stock = courierStockRepository
                        .findByCourierIdAndProductId(order.getUser().getId(), item.getProduct().getId())
                        .orElseThrow(() -> new NotFoundException("stock not found"));

                changeStock(stock, item.getQuantity());
            }

            order.setOrderStatus(newStatus);
        }

        // 🟢 DELIVERED
        else if (newStatus == OrderStatus.DELIVERED) {

            order.setOrderStatus(newStatus);

            // Only cash payments are physically collected by the courier and must be handed
            // over to the cash register; card payments never pass through the courier's hands.
            if (order.getPaymentType() != PaymentType.CARD) {
                log.info("save cash");

                CashRegisterDTO dto = CashRegisterDTO.builder()
                        .courierId(order.getUser().getId())
                        .orderId(order.getId())
                        .orderTotalSum(order.getTotalSum())
                        .build();

                cashRegisterService.save(dto);
            } else {
                log.info("order {} paid by card, no courier cash entry", order.getId());
            }

            for (OrderItem item : items) {

                log.info("save sale log");

                SaleLogDTO saleLogDTO = SaleLogDTO.builder()
                        .orderId(order.getId())
                        .categoryId(item.getProduct().getCategory().getId())
                        .categoryName(item.getProduct().getCategory().getName())
                        .customerName(order.getCustomer().getFullName())
                        .customerPhone(order.getCustomer().getPhone())
                        .customerAddress(order.getAddress())
                        .productName(item.getProduct().getName())
                        .productPriceCost(item.getPrice())
                        .quantity(item.getQuantity())
                        .totalSum(item.getTotalSum())
                        .isBonus(item.getIsBonus())
                        .build();

                saleLogService.save(saleLogDTO);
            }
        }

        // 🔵 boshqa statuslar
        else {
            order.setOrderStatus(newStatus);
        }

        saveStaffStatusComment(order, comment);
    }

    private void saveStaffStatusComment(Order order, String comment) {
        if (comment == null || comment.isBlank()) {
            return;
        }
        UserResponse currentUser = userService.getCurrentUser();
        if (currentUser == null || (currentUser.getRole() != Role.ADMIN && currentUser.getRole() != Role.OPERATOR)) {
            return;
        }
        String author = currentUser.getFullName() != null && !currentUser.getFullName().isBlank()
                ? currentUser.getFullName()
                : currentUser.getUsername();
        String stored = author + ": " + comment.trim();
        if (stored.length() > 255) {
            stored = stored.substring(0, 255);
        }
        OrderDeliveredInfo info = OrderDeliveredInfo.builder()
                .order(order)
                .comment(stored)
                .image("no_image.png")
                .build();
        orderDeliveredInfoRepository.save(info);
    }

    @Override
    public List<OrderDetailResponse> findOrdersByUserAndStatus(
            Long userId,
            OrderStatus orderStatus,
            LocalDateTime startDate,
            LocalDateTime endDate) {

        LocalDateTime start;
        LocalDateTime end;

        if (startDate != null && endDate != null) {
            // custom range
            start = startDate;
            end = endDate;
        } else {
            // last 2 months (including current month)
            LocalDateTime now = LocalDateTime.now();

            start = now.minusMonths(1) // previous month
                    .withDayOfMonth(1)
                    .withHour(0)
                    .withMinute(0)
                    .withSecond(0)
                    .withNano(0);

            end = now.plusMonths(1) // next month start
                    .withDayOfMonth(1)
                    .withHour(0)
                    .withMinute(0)
                    .withSecond(0)
                    .withNano(0);
        }

        return orderRepository
                .findOrdersByUserIdAndStatusAndCreatedAtBetween(
                        userId,
                        orderStatus,
                        start,
                        end
                )
                .stream()
                .map(this::mapToDetailResponse)
                .toList();
    }
    @Override
    public List<OrderDetailResponse> fetchOrdersByCourierAndStatus(Long userId, OrderStatus orderStatus) {
        User user = userRepository.findById(userId).orElseThrow(()->new NotFoundException("Courier not found"));
        return orderRepository.findOrdersByUserAndOrderStatusOrderByIdDesc(user, orderStatus)
                .stream()
                .map(this::mapToDetailResponse)
                .toList();
    }

    @Override
    public void setOrderStatusAndComment(Long orderId, String status, String comment, MultipartFile file) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow();
        String fileName;
        if (file == null) {
            fileName = "no_image.png";
        } else {
            fileName = storageService.store(file);
        }
        OrderDeliveredInfo info = new OrderDeliveredInfo();
        info.setOrder(order);
        info.setComment(comment);
        info.setImage(fileName);
        info.setCreatedAt(LocalDateTime.now());
        orderDeliveredInfoRepository.save(info);
        // status update
       updateStatus(orderId, status);
    }

    @Override
    public OrderStatResponse orderStatResponse() {
        LocalDate today = LocalDate.now();

        LocalDate startDay = today;
        LocalDate endDay = today;

        LocalDate startMonth = today.withDayOfMonth(1);
        LocalDate endMonth = today.withDayOfMonth(today.lengthOfMonth());

        return orderRepository.getStatistics(startDay,endDay,startMonth,endMonth);
    }

    @Override
    public List<DailyStatDTO> getDailyStats() {

        LocalDate today = LocalDate.now();
        LocalDate start = today.withDayOfMonth(1);
        LocalDate end = today;

        List<DailyStatDTO> dbData = orderRepository.getDailyStats(start, end);

        Map<LocalDate, DailyStatDTO> map = dbData.stream()
                .collect(Collectors.toMap(DailyStatDTO::getDate, d -> d));

        List<DailyStatDTO> result = new ArrayList<>();

        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {

            LocalDate finalD = d;
            result.add(
                    map.getOrDefault(d,
                            new DailyStatDTO() {
                                public LocalDate getDate() { return finalD; }
                                public Long getOrdersCount() { return 0L; }
                                public Long getDeliveredCount() { return 0L; }
                                public Long getCancelledCount() { return 0L; }
                                public BigDecimal getDeliveredSum() { return BigDecimal.ZERO; }
                                public BigDecimal getCancelledSum() { return BigDecimal.ZERO; }
                                public BigDecimal getDeliveredBonusSum() { return BigDecimal.ZERO; }
                            }
                    )
            );
        }

        return result;
    }

    @Override
    public List<BigDecimal> getMonthlySales(int year) {
        Map<Integer, BigDecimal> byMonth = orderRepository.getMonthlySales(year).stream()
                .collect(Collectors.toMap(
                        MonthlyStatDTO::getMonth,
                        d -> d.getTotalSum() != null ? d.getTotalSum() : BigDecimal.ZERO,
                        (a, b) -> a
                ));

        List<BigDecimal> result = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            result.add(byMonth.getOrDefault(m, BigDecimal.ZERO));
        }
        return result;
    }

    @Override
    public List<CourierMonthlyStatProjection> getCourierMonthStats() {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDateTime start = monthStart.atStartOfDay();
        LocalDateTime end = LocalDate.now().plusDays(1).atStartOfDay();
        return getCourierMonthStats(start, end);
    }

    @Override
    public List<CourierMonthlyStatProjection> getCourierMonthStats(LocalDateTime start, LocalDateTime end) {
        return orderRepository.getCourierStats(start, end);
    }

    @Override
    public Long pendingOrderCount(Long courierId) {
        return orderRepository.pendingOrderCount(courierId);
    }

    @Override
    @Transactional
    public void update(Long id, OrderDTO dto) {

        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("Order must contain items");
        }

        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        if (!OrderStatus.ACTIVE.contains(order.getOrderStatus())) {
            throw new IllegalArgumentException("Finished order cannot be edited");
        }

        Long courierId = order.getUser().getId();

        // Bonus and paid items of one product share the same courier stock row,
        // so stock is reconciled by the per-product quantity difference.
        Map<Long, BigDecimal> oldQtyByProduct = new HashMap<>();
        for (OrderItem item : order.getOrderItems()) {
            oldQtyByProduct.merge(item.getProduct().getId(), item.getQuantity(), BigDecimal::add);
        }

        Map<Long, BigDecimal> newQtyByProduct = new HashMap<>();
        for (OrderItemDTO item : dto.getItems()) {
            if (item.getProductId() == null || item.getQuantity() == null
                    || item.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Quantity must be greater than 0");
            }
            newQtyByProduct.merge(item.getProductId(), item.getQuantity(), BigDecimal::add);
        }

        Set<Long> productIds = new HashSet<>(oldQtyByProduct.keySet());
        productIds.addAll(newQtyByProduct.keySet());

        Map<Long, Product> productMap = productRepository.findAllById(newQtyByProduct.keySet()).stream()
                .filter(p -> p.getStatus() == Status.ACTIVE)
                .collect(Collectors.toMap(Product::getId, p -> p));

        Map<Long, CourierStock> stockMap = courierStockRepository
                .findAllByCourierIdAndProductIdIn(courierId, new ArrayList<>(productIds))
                .stream()
                .collect(Collectors.toMap(CourierStock::getProductId, s -> s, (a, b) -> a));

        for (Long productId : productIds) {
            CourierStock stock = stockMap.get(productId);
            if (stock == null) {
                throw new NotFoundException("Courier stock not found for product " + productId);
            }
            BigDecimal diff = newQtyByProduct.getOrDefault(productId, BigDecimal.ZERO)
                    .subtract(oldQtyByProduct.getOrDefault(productId, BigDecimal.ZERO));
            if (diff.signum() > 0 && stock.getQuantity().compareTo(diff) < 0) {
                throw new IllegalArgumentException(
                        "Mahsulot yetarli emas. Product: " + stock.getProductName()
                                + ", mavjud: " + stock.getQuantity()
                                + ", kerak: " + diff);
            }
            changeStock(stock, diff.negate());
        }

        BigDecimal totalSum = BigDecimal.ZERO;
        List<OrderItem> updatedItems = new ArrayList<>();
        for (OrderItemDTO dtoItem : dto.getItems()) {
            Product product = productMap.get(dtoItem.getProductId());
            if (product == null) {
                throw new NotFoundException("Product not found: " + dtoItem.getProductId());
            }
            boolean bonus = Boolean.TRUE.equals(dtoItem.getIsBonus());
            BigDecimal price = product.getPriceCost();
            BigDecimal total = bonus ? BigDecimal.ZERO : dtoItem.getQuantity().multiply(price);
            totalSum = totalSum.add(total);

            updatedItems.add(OrderItem.builder()
                    .product(product)
                    .quantity(dtoItem.getQuantity())
                    .price(price)
                    .totalSum(total)
                    .isBonus(bonus)
                    .order(order)
                    .build());
        }

        // =========================
        // 💾 SAVE
        // =========================
        order.getOrderItems().clear();

        for (OrderItem item : updatedItems) {
            item.setOrder(order);
            order.getOrderItems().add(item);
        }

        order.setTotalSum(totalSum);

        orderRepository.save(order);
    }

    private void applyLocation(Order order, OrderDTO dto) {
        if (dto.getRegionId() == null || dto.getDistrictId() == null) {
            throw new BadRequestException("Region and district are required");
        }
        Region region = locationService.requireRegion(dto.getRegionId());
        District district = locationService.requireDistrict(dto.getDistrictId());
        if (!district.getRegion().getId().equals(region.getId())) {
            throw new BadRequestException("District does not belong to the region");
        }
        order.setRegion(region);
        order.setDistrict(district);
    }

    private void changeStock(CourierStock stock, BigDecimal delta) {
        BigDecimal quantity = stock.getQuantity().add(delta);
        stock.setQuantity(quantity);
        if (stock.getProductPrice() != null) {
            stock.setTotalAmount(quantity.multiply(stock.getProductPrice()));
        }
    }

    @Override
    public BigDecimal orderBonusSum(Long orderId) {
        Order order = orderRepository.findOrderById(orderId).orElseThrow();
        BigDecimal sum = BigDecimal.ZERO;
        for(OrderItem item : order.getOrderItems()) {
            if(Boolean.TRUE.equals(item.getIsBonus())){
               sum =  sum.add(item.getQuantity().multiply(item.getProduct().getPriceCost()));
            }
        }
        return sum;
    }


    private OrderResponse mapToOrderResponse(Order order) {
        BigDecimal orderBonusSum = orderBonusSum(order.getId());
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getFullName(),
                order.getAddress(),
                order.getCustomer().getPhone(),
                order.getTotalSum(),
                orderBonusSum,
                order.getOrderStatus(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getUser().getFullName(),
                order.getPaymentType(),
                order.getRegion() == null ? null : order.getRegion().getName(),
                order.getDistrict() == null ? null : order.getDistrict().getName()
        );
    }

    private OrderDetailResponse mapToDetailResponse(Order order) {
        UserResponse courier = new UserResponse(order.getUser().getId(), order.getUser().getWorkPhone(), order.getUser().getFullName());
        String phone = order.getCustomer().getPhone();
        if (phone != null && !phone.startsWith("+")) {
            phone = "+" + phone;
        }
        List<OrderItemResponse> items = new ArrayList<>();
        for (OrderItem item : order.getOrderItems()) {
            CourierStock stock = courierStockRepository.findByCourierIdAndProductId(courier.getId(), item.getProduct().getId()).orElseThrow();
            OrderItemResponse response = OrderItemResponse.builder()
                    .id(item.getId())
                    .productId(item.getProduct().getId())
                    .storeQuantity(stock.getQuantity())
                    .productName(item.getProduct().getName())
                    .price(item.getPrice())
                    .quantity(item.getQuantity())
                    .totalSum(item.getTotalSum())
                    .isBonus(item.getIsBonus())
                    .type(item.getProduct().getUnitType().getLabel())
                    .build();
            items.add(response);
        }
        return new OrderDetailResponse(
                order.getId(),
                order.getCustomer().getFullName(),
                phone,
                order.getOrderNumber(),
                order.getCreatedAt(),
                order.getAddress(),
                order.getRegion() == null ? null : order.getRegion().getName(),
                order.getDistrict() == null ? null : order.getDistrict().getName(),
                order.getHome(),
                order.getEntrance(),
                order.getApartment(),
                order.getFloor(),
                order.getOrientations(),
                order.getOrderStatus(),
                order.getTotalSum(),
                courier,
                items
        );
    }
}
