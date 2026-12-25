package uz.uwon.pharm.inventory;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.uwon.pharm.courierStock.CourierStock;
import uz.uwon.pharm.courierStock.CourierStockRepository;
import uz.uwon.pharm.courierStockHistory.CourierStockHistory;
import uz.uwon.pharm.courierStockHistory.CourierStockHistoryRepository;
import uz.uwon.pharm.courierStockHistory.StockActionType;
import uz.uwon.pharm.exceptions.BadRequestException;
import uz.uwon.pharm.exceptions.NotFoundException;
import uz.uwon.pharm.order.OrderStatus;
import uz.uwon.pharm.orderitem.OrderItemRepository;
import uz.uwon.pharm.product.Product;
import uz.uwon.pharm.product.ProductRepository;
import uz.uwon.pharm.store.Store;
import uz.uwon.pharm.store.StoreRepository;
import uz.uwon.pharm.storeHistory.StoreHistory;
import uz.uwon.pharm.storeHistory.StoreHistoryRepository;
import uz.uwon.pharm.users.Role;
import uz.uwon.pharm.users.User;
import uz.uwon.pharm.users.UserRepository;
import uz.uwon.pharm.users.UserResponse;
import uz.uwon.pharm.users.UserService;
import uz.uwon.pharm.utils.Status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class InventoryService {

    private static final Set<InventoryStatus> OPEN = EnumSet.of(InventoryStatus.COUNTING, InventoryStatus.REVIEW);

    private final InventorySessionRepository sessionRepository;
    private final InventoryLineRepository lineRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final StoreHistoryRepository storeHistoryRepository;
    private final CourierStockRepository courierStockRepository;
    private final CourierStockHistoryRepository courierStockHistoryRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public List<InventorySessionResponse> list() {
        return sessionRepository.findAllByOrderByIdDesc().stream()
                .map(session -> toResponse(session, false, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public InventorySessionResponse get(Long id) {
        InventorySession session = requireSession(id);
        return toResponse(session, true, false);
    }

    @Transactional(readOnly = true)
    public InventorySessionResponse currentForCourier() {
        User courier = currentUserEntity();
        if (courier.getRole() != Role.COURIER) {
            throw new BadRequestException("Faqat kuryer uchun");
        }
        InventorySession session = sessionRepository.findFirstByStatusInOrderByIdDesc(OPEN)
                .orElseThrow(() -> new NotFoundException("Ochiq inventarizatsiya yo'q"));
        if (!courierCanAccess(session, courier.getId())) {
            throw new NotFoundException("Ochiq inventarizatsiya yo'q");
        }
        boolean hideSystem = session.getStatus() == InventoryStatus.COUNTING;
        InventorySessionResponse response = toResponse(session, true, hideSystem);
        List<InventoryLineResponse> own = response.getLines().stream()
                .filter(line -> courier.getId().equals(line.getCourierId()))
                .toList();
        return copyWithLines(response, own);
    }

    public InventorySessionResponse create(InventoryCreateRequest request) {
        if (request.getScope() == null) {
            throw new BadRequestException("Inventarizatsiya turi majburiy");
        }
        if (sessionRepository.existsByStatusIn(OPEN)) {
            throw new BadRequestException("Ochiq inventarizatsiya bor. Avval uni yoping.");
        }

        User creator = currentUserEntity();
        User courier = null;
        if (request.getScope() == InventoryScope.COURIER) {
            if (request.getCourierId() == null) {
                throw new BadRequestException("Kuryer tanlanishi kerak");
            }
            courier = userRepository.findById(request.getCourierId())
                    .orElseThrow(() -> new NotFoundException("Kuryer topilmadi"));
            if (courier.getRole() != Role.COURIER || courier.getStatus() != Status.ACTIVE) {
                throw new BadRequestException("Faqat faol kuryer sanaladi");
            }
        }

        LocalDateTime now = LocalDateTime.now();
        InventorySession session = sessionRepository.save(InventorySession.builder()
                .scope(request.getScope())
                .courier(courier)
                .status(InventoryStatus.COUNTING)
                .comment(trimToNull(request.getComment()))
                .createdBy(creator)
                .createdAt(now)
                .snapshotAt(now)
                .build());

        List<InventoryLine> lines = snapshot(session);
        if (lines.isEmpty()) {
            throw new BadRequestException("Sanash uchun mahsulot topilmadi");
        }
        lineRepository.saveAll(lines);
        return toResponse(session, true, false);
    }

    public InventorySessionResponse saveCounts(Long sessionId, InventoryCountRequest request, boolean courierOnly) {
        InventorySession session = requireSession(sessionId);
        if (session.getStatus() != InventoryStatus.COUNTING) {
            throw new BadRequestException("Sanash faqat ochiq sessiyada kiritiladi");
        }
        applyCounts(session, request, courierOnly, false);
        return courierOnly ? currentForCourier() : get(sessionId);
    }

    public InventorySessionResponse submit(Long sessionId, boolean courierOnly) {
        InventorySession session = requireSession(sessionId);
        if (session.getStatus() != InventoryStatus.COUNTING) {
            throw new BadRequestException("Sessiya sanash holatida emas");
        }
        List<InventoryLine> lines = visibleLines(session, courierOnly);
        boolean missing = lines.stream().anyMatch(line -> line.getCountedQty() == null);
        if (missing) {
            throw new BadRequestException("Barcha mahsulotlar sanalishi kerak. Yo'q bo'lsa 0 yozing.");
        }
        if (courierOnly && session.getScope() == InventoryScope.FULL) {
            boolean othersMissing = lineRepository.findBySessionIdOrderByIdAsc(session.getId()).stream()
                    .anyMatch(line -> line.getCountedQty() == null);
            if (!othersMissing) {
                session.setStatus(InventoryStatus.REVIEW);
                session.setSubmittedAt(LocalDateTime.now());
            }
            return currentForCourier();
        }
        session.setStatus(InventoryStatus.REVIEW);
        session.setSubmittedAt(LocalDateTime.now());
        return toResponse(session, true, false);
    }

    public InventorySessionResponse saveRecount(Long sessionId, InventoryCountRequest request) {
        InventorySession session = requireSession(sessionId);
        if (session.getStatus() != InventoryStatus.REVIEW) {
            throw new BadRequestException("Qayta sanash faqat tekshiruvda kiritiladi");
        }
        applyCounts(session, request, false, true);
        return toResponse(session, true, false);
    }

    public InventorySessionResponse approve(Long sessionId) {
        InventorySession session = requireSession(sessionId);
        if (session.getStatus() != InventoryStatus.REVIEW) {
            throw new BadRequestException("Tasdiqlash uchun avval sanash yakunlanishi kerak");
        }
        List<InventoryLine> lines = lineRepository.findBySessionIdOrderByIdAsc(session.getId());
        for (InventoryLine line : lines) {
            BigDecimal firstVariance = nz(line.getCountedQty()).subtract(nz(line.getSystemQty()));
            if (firstVariance.compareTo(BigDecimal.ZERO) != 0 && line.getRecountQty() == null) {
                throw new BadRequestException("Farqli qatorlar qayta sanalishi kerak: " + line.getProductName());
            }
            BigDecimal finalQty = finalQty(line);
            BigDecimal variance = finalQty.subtract(nz(line.getSystemQty()));
            if (variance.compareTo(BigDecimal.ZERO) != 0 && isBlank(line.getReason())) {
                throw new BadRequestException("Farq sababi majburiy: " + line.getProductName());
            }
            assertUnchanged(line);
        }
        for (InventoryLine line : lines) {
            applyLine(session, line);
        }
        session.setStatus(InventoryStatus.APPROVED);
        session.setApprovedAt(LocalDateTime.now());
        session.setApprovedBy(currentUserEntity());
        return toResponse(session, true, false);
    }

    public InventorySessionResponse cancel(Long sessionId) {
        InventorySession session = requireSession(sessionId);
        if (!OPEN.contains(session.getStatus())) {
            throw new BadRequestException("Faqat ochiq sessiya bekor qilinadi");
        }
        session.setStatus(InventoryStatus.CANCELLED);
        session.setCancelledAt(LocalDateTime.now());
        return toResponse(session, true, false);
    }

    private List<InventoryLine> snapshot(InventorySession session) {
        List<Product> products = productRepository.findAllProductByStatusOrderBySortNumberAsc(Status.ACTIVE);
        Map<Long, Product> productMap = new LinkedHashMap<>();
        for (Product product : products) {
            productMap.put(product.getId(), product);
        }
        List<InventoryLine> lines = new ArrayList<>();
        if (session.getScope() == InventoryScope.WAREHOUSE || session.getScope() == InventoryScope.FULL) {
            for (Product product : products) {
                BigDecimal qty = storeRepository.findByProduct_IdAndStatus(product.getId(), Status.ACTIVE)
                        .map(store -> nz(store.getQuantity()))
                        .orElse(BigDecimal.ZERO);
                lines.add(warehouseLine(session, product, qty));
            }
        }
        if (session.getScope() == InventoryScope.COURIER) {
            lines.addAll(courierLines(session, session.getCourier(), productMap));
        }
        if (session.getScope() == InventoryScope.FULL) {
            for (User courier : userRepository.findUsersByRoleAndStatus(Role.COURIER, Status.ACTIVE)) {
                lines.addAll(courierLines(session, courier, productMap));
            }
        }
        return lines;
    }

    private List<InventoryLine> courierLines(InventorySession session, User courier, Map<Long, Product> products) {
        Map<Long, BigDecimal> free = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (CourierStock stock : courierStockRepository.findCourierStockByCourierIdOrderByIdAsc(courier.getId())) {
            free.put(stock.getProductId(), nz(stock.getQuantity()));
            names.put(stock.getProductId(), stock.getProductName());
        }
        Map<Long, BigDecimal> reserved = new HashMap<>();
        for (OrderItemRepository.ReservedStockView view
                : orderItemRepository.reservedByCourier(courier.getId(), OrderStatus.ACTIVE)) {
            reserved.put(view.getProductId(), nz(view.getQuantity()));
        }
        Set<Long> productIds = new java.util.LinkedHashSet<>();
        productIds.addAll(free.keySet());
        productIds.addAll(reserved.keySet());
        List<InventoryLine> lines = new ArrayList<>();
        for (Long productId : productIds) {
            Product product = products.get(productId);
            if (product == null) {
                product = productRepository.findById(productId).orElse(null);
            }
            if (product == null) continue;
            BigDecimal reservedQty = reserved.getOrDefault(productId, BigDecimal.ZERO);
            BigDecimal systemQty = free.getOrDefault(productId, BigDecimal.ZERO).add(reservedQty);
            if (systemQty.compareTo(BigDecimal.ZERO) <= 0) continue;
            lines.add(InventoryLine.builder()
                    .session(session)
                    .location(InventoryLocation.COURIER)
                    .courier(courier)
                    .productId(product.getId())
                    .productName(product.getName() != null ? product.getName() : names.get(productId))
                    .unitType(product.getUnitType())
                    .systemQty(systemQty)
                    .reservedQty(reservedQty)
                    .build());
        }
        return lines;
    }

    private InventoryLine warehouseLine(InventorySession session, Product product, BigDecimal qty) {
        return InventoryLine.builder()
                .session(session)
                .location(InventoryLocation.WAREHOUSE)
                .productId(product.getId())
                .productName(product.getName())
                .unitType(product.getUnitType())
                .systemQty(qty)
                .reservedQty(BigDecimal.ZERO)
                .build();
    }

    private void applyCounts(InventorySession session, InventoryCountRequest request, boolean courierOnly, boolean recount) {
        if (request == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new BadRequestException("Sanash qatorlari bo'sh");
        }
        User actor = currentUserEntity();
        Map<Long, InventoryLine> lines = new HashMap<>();
        for (InventoryLine line : lineRepository.findBySessionIdOrderByIdAsc(session.getId())) {
            lines.put(line.getId(), line);
        }
        for (InventoryCountItem item : request.getItems()) {
            if (item.getLineId() == null) {
                throw new BadRequestException("Qator tanlanmagan");
            }
            InventoryLine line = lines.get(item.getLineId());
            if (line == null) {
                throw new NotFoundException("Inventar qatori topilmadi");
            }
            if (courierOnly && (actor.getRole() != Role.COURIER
                    || line.getCourier() == null
                    || !actor.getId().equals(line.getCourier().getId()))) {
                throw new BadRequestException("Faqat o'z mahsulotingizni sanashingiz mumkin");
            }
            if (item.getQuantity() == null || item.getQuantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("Sanalgan miqdor 0 yoki undan katta bo'lishi kerak");
            }
            if (recount) {
                line.setRecountQty(item.getQuantity());
            } else {
                line.setCountedQty(item.getQuantity());
                line.setCountedAt(LocalDateTime.now());
            }
            if (!isBlank(item.getReason())) {
                line.setReason(item.getReason().trim());
            }
        }
    }

    private void assertUnchanged(InventoryLine line) {
        BigDecimal current = currentPhysical(line);
        if (current.compareTo(nz(line.getSystemQty())) != 0) {
            throw new BadRequestException(
                    line.getProductName() + " qoldig'i snapshotdan keyin o'zgargan. Sessiyani bekor qilib qayta oching.");
        }
    }

    private BigDecimal currentPhysical(InventoryLine line) {
        if (line.getLocation() == InventoryLocation.WAREHOUSE) {
            return storeRepository.findByProduct_IdAndStatus(line.getProductId(), Status.ACTIVE)
                    .map(store -> nz(store.getQuantity()))
                    .orElse(BigDecimal.ZERO);
        }
        Long courierId = line.getCourier().getId();
        BigDecimal free = courierStockRepository.findByCourierIdAndProductId(courierId, line.getProductId())
                .map(stock -> nz(stock.getQuantity()))
                .orElse(BigDecimal.ZERO);
        BigDecimal reserved = orderItemRepository.reservedByCourier(courierId, OrderStatus.ACTIVE).stream()
                .filter(view -> line.getProductId().equals(view.getProductId()))
                .map(view -> nz(view.getQuantity()))
                .findFirst()
                .orElse(BigDecimal.ZERO);
        return free.add(reserved);
    }

    private void applyLine(InventorySession session, InventoryLine line) {
        BigDecimal finalQty = finalQty(line);
        BigDecimal variance = finalQty.subtract(nz(line.getSystemQty()));
        if (variance.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        String comment = "Inventarizatsiya #" + session.getId()
                + (isBlank(line.getReason()) ? "" : ": " + line.getReason());
        if (line.getLocation() == InventoryLocation.WAREHOUSE) {
            applyWarehouse(line, finalQty, variance, comment);
        } else {
            applyCourier(line, finalQty, comment);
        }
    }

    private void applyWarehouse(InventoryLine line, BigDecimal finalQty, BigDecimal variance, String comment) {
        Product product = productRepository.findById(line.getProductId())
                .orElseThrow(() -> new NotFoundException("Mahsulot topilmadi"));
        Store store = storeRepository.findByProduct_IdAndStatus(product.getId(), Status.ACTIVE)
                .orElseGet(() -> storeRepository.save(Store.builder()
                        .product(product)
                        .quantity(BigDecimal.ZERO)
                        .totalAmount(BigDecimal.ZERO)
                        .status(Status.ACTIVE)
                        .build()));
        store.setQuantity(finalQty);
        store.setTotalAmount(finalQty.multiply(nz(product.getPrice())));
        storeRepository.save(store);
        storeHistoryRepository.save(StoreHistory.builder()
                .storeId(store.getId())
                .productName(product.getName())
                .quantity(variance)
                .priceCost(product.getPrice())
                .totalAmount(variance.multiply(nz(product.getPrice())))
                .dateOfArrival(LocalDate.now())
                .comment(comment)
                .status(Status.ACTIVE)
                .build());
    }

    private void applyCourier(InventoryLine line, BigDecimal finalQty, String comment) {
        Long courierId = line.getCourier().getId();
        BigDecimal reserved = nz(line.getReservedQty());
        BigDecimal newFree = finalQty.subtract(reserved);
        if (newFree.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(
                    line.getProductName() + " sanalgan soni ochiq buyurtmadan kam. Avval buyurtmani hal qiling.");
        }
        Product product = productRepository.findById(line.getProductId())
                .orElseThrow(() -> new NotFoundException("Mahsulot topilmadi"));
        CourierStock stock = courierStockRepository.findByCourierIdAndProductId(courierId, line.getProductId())
                .orElseGet(() -> CourierStock.builder()
                        .courierId(courierId)
                        .productId(product.getId())
                        .productName(product.getName())
                        .productPrice(product.getPriceCost())
                        .quantity(BigDecimal.ZERO)
                        .totalAmount(BigDecimal.ZERO)
                        .unitType(product.getUnitType())
                        .build());
        BigDecimal before = nz(stock.getQuantity());
        stock.setQuantity(newFree);
        stock.setTotalAmount(newFree.multiply(nz(stock.getProductPrice() != null ? stock.getProductPrice() : product.getPriceCost())));
        courierStockRepository.save(stock);
        BigDecimal change = newFree.subtract(before);
        courierStockHistoryRepository.save(CourierStockHistory.builder()
                .courierId(courierId)
                .productId(product.getId())
                .productName(product.getName())
                .beforeQuantity(before)
                .changeQuantity(change)
                .afterQuantity(newFree)
                .productPrice(stock.getProductPrice())
                .totalAmount(nz(stock.getProductPrice()).multiply(change))
                .unitType(stock.getUnitType())
                .actionType(StockActionType.INVENTORY)
                .comment(comment)
                .build());
    }

    private InventorySession requireSession(Long id) {
        return sessionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Inventarizatsiya topilmadi"));
    }

    private List<InventoryLine> visibleLines(InventorySession session, boolean courierOnly) {
        List<InventoryLine> lines = lineRepository.findBySessionIdOrderByIdAsc(session.getId());
        if (!courierOnly) return lines;
        Long courierId = currentUserEntity().getId();
        return lines.stream()
                .filter(line -> line.getCourier() != null && courierId.equals(line.getCourier().getId()))
                .toList();
    }

    private boolean courierCanAccess(InventorySession session, Long courierId) {
        if (session.getScope() == InventoryScope.FULL) return true;
        return session.getScope() == InventoryScope.COURIER
                && session.getCourier() != null
                && courierId.equals(session.getCourier().getId());
    }

    private User currentUserEntity() {
        UserResponse current = userService.getCurrentUser();
        return userRepository.findById(current.getId())
                .orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
    }

    private InventorySessionResponse toResponse(InventorySession session, boolean withLines, boolean hideSystem) {
        List<InventoryLine> lines = withLines
                ? lineRepository.findBySessionIdOrderByIdAsc(session.getId())
                : lineRepository.findBySessionIdOrderByIdAsc(session.getId());
        int counted = 0;
        int mismatch = 0;
        BigDecimal shortage = BigDecimal.ZERO;
        BigDecimal surplus = BigDecimal.ZERO;
        BigDecimal shortageAmount = BigDecimal.ZERO;
        BigDecimal surplusAmount = BigDecimal.ZERO;
        Map<Long, BigDecimal> prices = productPrices(lines);
        List<InventoryLineResponse> lineResponses = new ArrayList<>();
        for (InventoryLine line : lines) {
            if (line.getCountedQty() != null) counted++;
            BigDecimal finalQty = line.getCountedQty() == null ? null : finalQty(line);
            BigDecimal variance = finalQty == null ? null : finalQty.subtract(nz(line.getSystemQty()));
            BigDecimal unitPrice = prices.getOrDefault(line.getProductId(), BigDecimal.ZERO);
            BigDecimal varianceAmount = variance == null ? null : variance.multiply(unitPrice);
            boolean lineMismatch = variance != null && variance.compareTo(BigDecimal.ZERO) != 0;
            if (lineMismatch) {
                mismatch++;
                if (variance.compareTo(BigDecimal.ZERO) < 0) {
                    shortage = shortage.add(variance.abs());
                    shortageAmount = shortageAmount.add(varianceAmount.abs());
                } else {
                    surplus = surplus.add(variance);
                    surplusAmount = surplusAmount.add(varianceAmount);
                }
            }
            if (withLines) {
                BigDecimal reservedQty = nz(line.getReservedQty());
                BigDecimal systemQty = nz(line.getSystemQty());
                BigDecimal freeQty = line.getLocation() == InventoryLocation.WAREHOUSE
                        ? systemQty
                        : systemQty.subtract(reservedQty);
                lineResponses.add(InventoryLineResponse.builder()
                        .id(line.getId())
                        .location(line.getLocation())
                        .courierId(line.getCourier() != null ? line.getCourier().getId() : null)
                        .courierName(line.getCourier() != null ? line.getCourier().getFullName() : null)
                        .productId(line.getProductId())
                        .productName(line.getProductName())
                        .unitType(line.getUnitType())
                        .systemQty(hideSystem ? null : line.getSystemQty())
                        .reservedQty(hideSystem ? null : line.getReservedQty())
                        .freeQty(hideSystem ? null : freeQty)
                        .countedQty(line.getCountedQty())
                        .recountQty(hideSystem ? null : line.getRecountQty())
                        .finalQty(hideSystem ? null : finalQty)
                        .variance(hideSystem ? null : variance)
                        .unitPrice(hideSystem ? null : unitPrice)
                        .varianceAmount(hideSystem ? null : varianceAmount)
                        .reason(line.getReason())
                        .countedAt(line.getCountedAt())
                        .mismatch(!hideSystem && lineMismatch)
                        .build());
            }
        }
        return InventorySessionResponse.builder()
                .id(session.getId())
                .scope(session.getScope())
                .courierId(session.getCourier() != null ? session.getCourier().getId() : null)
                .courierName(session.getCourier() != null ? session.getCourier().getFullName() : null)
                .status(session.getStatus())
                .comment(session.getComment())
                .createdByName(session.getCreatedBy() != null ? session.getCreatedBy().getFullName() : null)
                .approvedByName(session.getApprovedBy() != null ? session.getApprovedBy().getFullName() : null)
                .createdAt(session.getCreatedAt())
                .snapshotAt(session.getSnapshotAt())
                .submittedAt(session.getSubmittedAt())
                .approvedAt(session.getApprovedAt())
                .cancelledAt(session.getCancelledAt())
                .lineCount(lines.size())
                .countedCount(counted)
                .mismatchCount(hideSystem ? 0 : mismatch)
                .shortageQty(hideSystem ? BigDecimal.ZERO : shortage)
                .surplusQty(hideSystem ? BigDecimal.ZERO : surplus)
                .shortageAmount(hideSystem ? BigDecimal.ZERO : shortageAmount)
                .surplusAmount(hideSystem ? BigDecimal.ZERO : surplusAmount)
                .blind(hideSystem)
                .lines(withLines ? lineResponses : null)
                .build();
    }

    private InventorySessionResponse copyWithLines(InventorySessionResponse source, List<InventoryLineResponse> lines) {
        int counted = (int) lines.stream().filter(line -> line.getCountedQty() != null).count();
        return InventorySessionResponse.builder()
                .id(source.getId())
                .scope(source.getScope())
                .courierId(source.getCourierId())
                .courierName(source.getCourierName())
                .status(source.getStatus())
                .comment(source.getComment())
                .createdByName(source.getCreatedByName())
                .approvedByName(source.getApprovedByName())
                .createdAt(source.getCreatedAt())
                .snapshotAt(source.getSnapshotAt())
                .submittedAt(source.getSubmittedAt())
                .approvedAt(source.getApprovedAt())
                .cancelledAt(source.getCancelledAt())
                .lineCount(lines.size())
                .countedCount(counted)
                .mismatchCount(source.isBlind() ? 0 : (int) lines.stream().filter(InventoryLineResponse::isMismatch).count())
                .shortageQty(source.getShortageQty())
                .surplusQty(source.getSurplusQty())
                .shortageAmount(source.getShortageAmount())
                .surplusAmount(source.getSurplusAmount())
                .blind(source.isBlind())
                .lines(lines)
                .build();
    }

    private Map<Long, BigDecimal> productPrices(List<InventoryLine> lines) {
        Map<Long, BigDecimal> prices = new HashMap<>();
        List<Long> ids = lines.stream().map(InventoryLine::getProductId).distinct().toList();
        if (ids.isEmpty()) return prices;
        for (Product product : productRepository.findAllById(ids)) {
            prices.put(product.getId(), nz(product.getPrice()));
        }
        return prices;
    }

    private static BigDecimal finalQty(InventoryLine line) {
        return line.getRecountQty() != null ? line.getRecountQty() : nz(line.getCountedQty());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
