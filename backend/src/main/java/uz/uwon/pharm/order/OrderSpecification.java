package uz.uwon.pharm.order;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import uz.uwon.pharm.category.Category;
import uz.uwon.pharm.customer.Customer;
import uz.uwon.pharm.location.District;
import uz.uwon.pharm.location.Region;
import uz.uwon.pharm.orderitem.OrderItem;
import uz.uwon.pharm.product.Product;
import uz.uwon.pharm.users.User;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;


public class OrderSpecification {

    public static Specification<Order> filter(
            Long id,
            String phone,
            List<OrderStatus> statuses,
            LocalDate from,
            LocalDate to,
            List<Long> userIds,
            List<Long> regionIds,
            List<Long> districtIds,
            List<Long> categoryIds
    ) {
        return (root, query, cb) -> {

            List<Predicate> predicates = new ArrayList<>();

            if (id != null) {
                predicates.add(cb.equal(root.get("id"), id));
            }

            if (phone != null && !phone.isBlank()) {
                Join<Order, Customer> customer = root.join("customer");
                predicates.add(cb.like(
                        cb.lower(customer.get("phone")),
                        "%" + phone.toLowerCase().trim() + "%"
                ));
            }

            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("orderStatus").in(statuses));
            }

            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("createdAt"),
                        from.atStartOfDay()
                ));
            }

            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("createdAt"),
                        to.atTime(23, 59, 59)
                ));
            }
            if (userIds != null && !userIds.isEmpty()) {
                Join<Order, User> userJoin = root.join("user", JoinType.LEFT);
                predicates.add(userJoin.get("id").in(userIds));
            }

            if (regionIds != null && !regionIds.isEmpty()) {
                Join<Order, Region> regionJoin = root.join("region", JoinType.LEFT);
                predicates.add(regionJoin.get("id").in(regionIds));
            }

            if (districtIds != null && !districtIds.isEmpty()) {
                Join<Order, District> districtJoin = root.join("district", JoinType.LEFT);
                predicates.add(districtJoin.get("id").in(districtIds));
            }

            if (categoryIds != null && !categoryIds.isEmpty()) {
                if (query != null) query.distinct(true);
                Join<Order, OrderItem> itemJoin = root.join("orderItems", JoinType.INNER);
                Join<OrderItem, Product> productJoin = itemJoin.join("product", JoinType.INNER);
                Join<Product, Category> categoryJoin = productJoin.join("category", JoinType.INNER);
                predicates.add(categoryJoin.get("id").in(categoryIds));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
