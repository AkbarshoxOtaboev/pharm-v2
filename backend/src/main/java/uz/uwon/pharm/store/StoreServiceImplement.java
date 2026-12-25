package uz.uwon.pharm.store;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.uwon.pharm.courierStock.CourierStockRepository;
import uz.uwon.pharm.exceptions.BadRequestException;
import uz.uwon.pharm.exceptions.NotFoundException;
import uz.uwon.pharm.order.OrderStatus;
import uz.uwon.pharm.orderitem.OrderItemRepository;
import uz.uwon.pharm.product.Product;
import uz.uwon.pharm.product.ProductRepository;
import uz.uwon.pharm.product.UnitType;
import uz.uwon.pharm.inventory.InventoryLockService;
import uz.uwon.pharm.storeHistory.StoreHistory;
import uz.uwon.pharm.storeHistory.StoreHistoryRepository;
import uz.uwon.pharm.utils.Status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@AllArgsConstructor
@Transactional
public class StoreServiceImplement implements StoreService {

    private final StoreRepository repository;
    private final StoreHistoryRepository historyRepository;
    private final CourierStockRepository courierStockRepository;
    private final OrderItemRepository orderItemRepository;
    private final InventoryLockService inventoryLockService;

    @Override
    public void saveArrivalProduct(Long storeId, StoreDTO dto) {
        inventoryLockService.assertWarehouseOpen();
        log.info("Finding store by id {}", storeId);
        Store store = repository.findByIdAndStatus(storeId, Status.ACTIVE).orElseThrow(()->new NotFoundException("Store not found with id " + storeId));
        BigDecimal incoming = requirePositive(dto.getQuantity(), "Kirim miqdori 0 dan katta bo‘lishi kerak");
        BigDecimal quantity = nz(store.getQuantity()).add(incoming);
        BigDecimal totalAmount = nz(store.getTotalAmount()).add(incoming.multiply(store.getProduct().getPrice()));
        store.setQuantity(quantity);
        store.setTotalAmount(totalAmount);
        store.setDateOfArrival(dto.getDateOfArrival());
        repository.save(store);

        StoreHistory history = StoreHistory.builder()
                .productName(store.getProduct().getName())
                .quantity(incoming)
                .priceCost(store.getProduct().getPrice())
                .totalAmount(incoming.multiply(store.getProduct().getPrice()))
                .dateOfArrival(dto.getDateOfArrival())
                .comment(dto.getComment())
                .status(Status.ACTIVE)
                .storeId(store.getId())
                .build();
        historyRepository.save(history);
    }

    @Override
    public StoreResponse findById(Long id) {
        log.info("Find store by id {} and map to store response", id);
        return mapToStoreResponse(repository.findByIdAndStatus(id, Status.ACTIVE).orElseThrow(()->new NotFoundException("Store not found")));
    }

    @Override
    public List<StoreResponse> findAll() {
        log.info("Fetching all active stores");
        return repository.findAllByStatusOrderByIdAsc(Status.ACTIVE)
                .stream()
                .map(this::mapToStoreResponse)
                .collect(Collectors.toList());
    }

    @Override
    public void updateArrivalProduct(Long id, StoreDTO dto) {
        inventoryLockService.assertWarehouseOpen();
        Store store = repository.findByIdAndStatus(id, Status.ACTIVE)
                .orElseThrow(() -> new NotFoundException("Store not found with id " + id));
        if (dto.getQuantity() == null || dto.getQuantity().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("To‘g‘ri qoldiq 0 yoki undan katta bo‘lishi kerak");
        }
        String comment = dto.getComment() == null ? "" : dto.getComment().trim();
        if (comment.isEmpty()) {
            throw new BadRequestException("Tuzatish uchun izoh majburiy");
        }
        BigDecimal current = nz(store.getQuantity());
        BigDecimal corrected = dto.getQuantity();
        BigDecimal delta = corrected.subtract(current);
        if (delta.compareTo(BigDecimal.ZERO) == 0) {
            throw new BadRequestException("Qoldiq o‘zgarmadi");
        }
        BigDecimal price = nz(store.getProduct().getPrice());
        store.setQuantity(corrected);
        store.setTotalAmount(nz(store.getTotalAmount()).add(delta.multiply(price)));
        if (dto.getDateOfArrival() != null) {
            store.setDateOfArrival(dto.getDateOfArrival());
        }
        repository.save(store);

        StoreHistory history = StoreHistory.builder()
                .productName(store.getProduct().getName())
                .quantity(delta)
                .priceCost(price)
                .totalAmount(delta.multiply(price))
                .dateOfArrival(dto.getDateOfArrival() != null ? dto.getDateOfArrival() : LocalDate.now())
                .comment("Tuzatish: " + comment)
                .status(Status.ACTIVE)
                .storeId(store.getId())
                .build();
        historyRepository.save(history);
    }

    private static BigDecimal requirePositive(BigDecimal quantity, String message) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException(message);
        }
        return quantity;
    }

    @Override
    public StoreStatisticsResponse getStoreStatistics() {
        return repository.getStoreStatistics();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockReportResponse> getStockReport() {
        Map<Long, Row> rows = new LinkedHashMap<>();

        for (Store store : repository.findAllByStatusOrderByIdAsc(Status.ACTIVE)) {
            Row row = rows.computeIfAbsent(store.getProduct().getId(), id -> new Row());
            row.name = store.getProduct().getName();
            row.unitType = store.getProduct().getUnitType();
            row.store = row.store.add(nz(store.getQuantity()));
        }
        for (CourierStockRepository.ProductTotalView v : courierStockRepository.totalsByProduct()) {
            Row row = rows.computeIfAbsent(v.getProductId(), id -> new Row());
            if (row.name == null) row.name = v.getProductName();
            row.courier = row.courier.add(nz(v.getQuantity()));
        }
        for (OrderItemRepository.ReservedProductView v
                : orderItemRepository.reservedAllByProduct(OrderStatus.ACTIVE)) {
            Row row = rows.computeIfAbsent(v.getProductId(), id -> new Row());
            if (row.name == null) row.name = v.getProductName();
            row.orders = row.orders.add(nz(v.getQuantity()));
        }

        return rows.entrySet().stream()
                .map(e -> new StockReportResponse(
                        e.getKey(),
                        e.getValue().name,
                        e.getValue().unitType,
                        e.getValue().store,
                        e.getValue().courier,
                        e.getValue().orders,
                        e.getValue().store.add(e.getValue().courier).add(e.getValue().orders)))
                .toList();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static class Row {
        String name;
        UnitType unitType;
        BigDecimal store = BigDecimal.ZERO;
        BigDecimal courier = BigDecimal.ZERO;
        BigDecimal orders = BigDecimal.ZERO;
    }

    private StoreResponse mapToStoreResponse(Store store){
        return new StoreResponse(
                store.getId(),
                store.getProduct().getName(),
                store.getProduct().getPrice(),
                store.getProduct().getPriceCost(),
                store.getProduct().getUnitType(),
                store.getQuantity(),
                store.getTotalAmount(),
                store.getDateOfArrival(),
                store.getStatus()
        );
    }
}
