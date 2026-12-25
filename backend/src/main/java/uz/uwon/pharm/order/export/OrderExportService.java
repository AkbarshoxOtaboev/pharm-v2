package uz.uwon.pharm.order.export;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import uz.uwon.pharm.location.Region;
import uz.uwon.pharm.location.RegionRepository;
import uz.uwon.pharm.order.Order;
import uz.uwon.pharm.order.OrderRepository;
import uz.uwon.pharm.order.OrderSpecification;
import uz.uwon.pharm.order.OrderStatus;
import uz.uwon.pharm.orderitem.OrderItem;
import uz.uwon.pharm.utils.Status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderExportService {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("dd_MM_yyyy");
    private static final DateTimeFormatter CELL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final OrderRepository orderRepository;
    private final RegionRepository regionRepository;
    private final OrderExportCatalogFactory catalogFactory;

    public record ExportFile(String filename, String sheetRegion, byte[] content) {}

    @Transactional(readOnly = true)
    public ExportFile export(
            List<Long> regionIds,
            List<Long> districtIds,
            List<Long> userIds,
            List<Long> categoryIds,
            List<OrderStatus> statuses,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        if (fromDate == null || toDate == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fromDate and toDate are required");
        }
        if (toDate.isBefore(fromDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "toDate must be on or after fromDate");
        }

        List<Region> regions = resolveRegions(regionIds);
        String regionTitle = regionTitle(regions);
        String sheetRegion = sheetRegion(regions);

        OrderExportCatalog catalog = catalogFactory.build(categoryIds);
        if (catalog.products().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No active products for Excel columns");
        }

        Specification<Order> spec = OrderSpecification.filter(
                null, null, statuses, fromDate, toDate, userIds, regionIds, districtIds, categoryIds
        );
        if (statuses == null || statuses.isEmpty()) {
            spec = spec.and((root, query, cb) -> cb.notEqual(root.get("orderStatus"), OrderStatus.DELETED));
        }

        List<Order> orders = orderRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "id"));
        List<OrderExportRow> rows = orders.stream().map(o -> toRow(o, catalog)).toList();

        try {
            byte[] bytes = OrderExcelWorkbookBuilder.build(
                    regionTitle,
                    dateLabel(fromDate, toDate),
                    rows,
                    catalog.productColumns(),
                    catalog.giftColumns()
            );
            String filename = sheetRegion.replace(' ', '_') + "_" + fileDate(fromDate, toDate) + ".xlsx";
            return new ExportFile(filename, sheetRegion, bytes);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Excel export failed: " + e.getMessage(), e);
        }
    }

    private List<Region> resolveRegions(List<Long> regionIds) {
        if (regionIds == null || regionIds.isEmpty()) return List.of();
        List<Region> regions = new ArrayList<>();
        for (Long regionId : regionIds) {
            Region region = regionRepository.findByIdAndStatus(regionId, Status.ACTIVE)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Region not found"));
            regions.add(region);
        }
        return regions;
    }

    private static String regionTitle(List<Region> regions) {
        if (regions.isEmpty()) return "Barcha viloyatlar";
        if (regions.size() == 1) return regions.get(0).getName();
        return regions.stream().map(Region::getName).collect(Collectors.joining(", "));
    }

    private static String sheetRegion(List<Region> regions) {
        if (regions.isEmpty()) return "Buyurtmalar";
        if (regions.size() == 1) return shortRegion(regions.get(0).getName());
        return regions.stream().map(r -> shortRegion(r.getName())).collect(Collectors.joining("_"));
    }

    private static String dateLabel(LocalDate from, LocalDate to) {
        if (from.equals(to)) return from.format(CELL_DATE);
        return from.format(CELL_DATE) + " — " + to.format(CELL_DATE);
    }

    private static String fileDate(LocalDate from, LocalDate to) {
        if (from.equals(to)) return from.format(FILE_DATE);
        return from.format(FILE_DATE) + "_" + to.format(FILE_DATE);
    }

    private OrderExportRow toRow(Order order, OrderExportCatalog catalog) {
        String name = order.getCustomer() != null ? nullToEmpty(order.getCustomer().getFullName()) : "";
        String phone = order.getCustomer() != null ? toNineDigits(order.getCustomer().getPhone()) : "";
        String address = buildAddress(order);

        Map<String, BigDecimal> items = new LinkedHashMap<>();
        Map<String, BigDecimal> gifts = new LinkedHashMap<>();

        List<OrderItem> orderItems = order.getOrderItems() != null ? order.getOrderItems() : List.of();
        for (OrderItem item : orderItems) {
            if (item.getProduct() == null || item.getProduct().getId() == null) continue;
            Long productId = item.getProduct().getId();
            BigDecimal qty = item.getQuantity() != null ? item.getQuantity() : BigDecimal.ZERO;
            boolean bonus = Boolean.TRUE.equals(item.getIsBonus());

            OrderExportCatalog.Column col = bonus
                    ? findByProductId(catalog.gifts(), productId)
                    : findByProductId(catalog.products(), productId);

            if (col == null && bonus) {
                OrderExportCatalog.Column paid = findByProductId(catalog.products(), productId);
                if (paid != null) {
                    col = findByProductId(catalog.gifts(), paid.productId());
                }
            }
            if (col == null) continue;

            Map<String, BigDecimal> target = bonus ? gifts : items;
            target.merge(col.column(), qty, BigDecimal::add);
        }

        String district = order.getDistrict() != null ? nullToEmpty(order.getDistrict().getName()) : "";
        String specialist = order.getUser() != null ? nullToEmpty(order.getUser().getFullName()) : "";

        return new OrderExportRow(
                name,
                address,
                phone,
                1,
                items,
                gifts,
                nullToEmpty(order.getOrientations()),
                district.trim(),
                specialist.trim()
        );
    }

    private static OrderExportCatalog.Column findByProductId(List<OrderExportCatalog.Column> cols, Long productId) {
        if (cols == null || productId == null) return null;
        for (OrderExportCatalog.Column c : cols) {
            if (Objects.equals(c.productId(), productId)) return c;
        }
        return null;
    }

    private static String buildAddress(Order order) {
        List<String> parts = new ArrayList<>();
        if (order.getAddress() != null && !order.getAddress().isBlank()) parts.add(order.getAddress().trim());
        if (order.getHome() != null && !order.getHome().isBlank()) parts.add("uy: " + order.getHome().trim());
        if (order.getEntrance() != null && !order.getEntrance().isBlank()) parts.add("podyezd: " + order.getEntrance().trim());
        if (order.getApartment() != null && !order.getApartment().isBlank()) parts.add("xonadon: " + order.getApartment().trim());
        if (order.getFloor() != null && !order.getFloor().isBlank()) parts.add("qavat: " + order.getFloor().trim());
        return String.join(", ", parts);
    }

    static String toNineDigits(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() >= 9) {
            return digits.substring(digits.length() - 9);
        }
        return digits;
    }

    private static String shortRegion(String name) {
        if (name == null || name.isBlank()) return "Region";
        return name.replace(" viloyati", "").replace(" Вилояти", "").trim();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
