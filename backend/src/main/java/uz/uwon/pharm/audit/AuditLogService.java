package uz.uwon.pharm.audit;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.uwon.pharm.exceptions.NotFoundException;
import uz.uwon.pharm.users.User;
import uz.uwon.pharm.users.UserRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private static final Pattern USERNAME_JSON = Pattern.compile("\"username\"\\s*:\\s*\"(.*?)\"");

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public void record(
            String method,
            String endpoint,
            String queryString,
            String ipAddress,
            String userAgent,
            String sessionId,
            String deviceId,
            int statusCode,
            long durationMs,
            String requestBody,
            String responseBody,
            String oldValue,
            String newValue
    ) {
        try {
            String sanitizedBody = AuditLogSanitizer.body(requestBody);
            User actor = resolveUser(sanitizedBody);
            boolean success = statusCode < 400;
            AuditLog entry = AuditLog.builder()
                    .userId(actor != null ? actor.getId() : null)
                    .username(actor != null ? actor.getUsername() : extractUsername(sanitizedBody))
                    .fullName(actor != null ? actor.getFullName() : null)
                    .role(actor != null && actor.getRole() != null ? actor.getRole().name() : currentRole())
                    .httpMethod(method)
                    .endpoint(AuditLogSanitizer.truncate(endpoint, 500))
                    .queryString(AuditLogSanitizer.truncate(queryString, 1000))
                    .ipAddress(AuditLogSanitizer.truncate(ipAddress, 64))
                    .userAgent(AuditLogSanitizer.truncate(userAgent, 500))
                    .sessionId(AuditLogSanitizer.truncate(sessionId, 64))
                    .deviceId(AuditLogSanitizer.truncate(deviceId, 64))
                    .statusCode(statusCode)
                    .durationMs(durationMs)
                    .success(success)
                    .action(resolveAction(method, endpoint))
                    .requestBody(sanitizedBody)
                    .errorMessage(success ? null : extractError(responseBody, statusCode))
                    .oldValue(AuditLogSanitizer.body(oldValue))
                    .newValue(AuditLogSanitizer.body(newValue))
                    .createdAt(LocalDateTime.now())
                    .build();
            auditLogRepository.save(entry);
        } catch (Exception ex) {
            log.warn("Audit log yozilmadi: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> search(
            String username,
            String httpMethod,
            String endpoint,
            String ipAddress,
            String action,
            Boolean success,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size
    ) {
        int pageSize = size <= 0 ? 50 : Math.min(size, 200);
        return auditLogRepository
                .findAll(spec(username, httpMethod, endpoint, ipAddress, action, success, fromDate, toDate),
                        PageRequest.of(Math.max(page, 0), pageSize, Sort.by(Sort.Direction.DESC, "id")))
                .map(AuditLogResponse::from);
    }

    @Transactional(readOnly = true)
    public byte[] exportExcel(
            String username,
            String httpMethod,
            String endpoint,
            String ipAddress,
            String action,
            Boolean success,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        List<AuditLog> rows = auditLogRepository.findAll(
                spec(username, httpMethod, endpoint, ipAddress, action, success, fromDate, toDate),
                PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "id"))
        ).getContent();
        try {
            return AuditLogExcelExporter.build(rows);
        } catch (Exception ex) {
            throw new IllegalStateException("Audit log Excel yaratilmadi", ex);
        }
    }

    private Specification<AuditLog> spec(
            String username,
            String httpMethod,
            String endpoint,
            String ipAddress,
            String action,
            Boolean success,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (username != null && !username.isBlank()) {
                String like = "%" + username.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), like),
                        cb.like(cb.lower(root.get("fullName")), like)
                ));
            }
            if (httpMethod != null && !httpMethod.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("httpMethod")), httpMethod.trim().toUpperCase(Locale.ROOT)));
            }
            if (endpoint != null && !endpoint.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("endpoint")), "%" + endpoint.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (ipAddress != null && !ipAddress.isBlank()) {
                predicates.add(cb.like(root.get("ipAddress"), "%" + ipAddress.trim() + "%"));
            }
            if (action != null && !action.isBlank()) {
                predicates.add(cb.equal(root.get("action"), action.trim().toUpperCase(Locale.ROOT)));
            }
            if (success != null) {
                predicates.add(cb.equal(root.get("success"), success));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate.atStartOfDay()));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate.atTime(LocalTime.MAX)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    @Transactional(readOnly = true)
    public AuditLogResponse get(Long id) {
        return auditLogRepository.findById(id)
                .map(AuditLogResponse::from)
                .orElseThrow(() -> new NotFoundException("Audit log topilmadi"));
    }

    private User resolveUser(String requestBody) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getName() != null
                && !"anonymousUser".equals(authentication.getName())) {
            return userRepository.findByUsername(authentication.getName()).orElse(null);
        }
        String username = extractUsername(requestBody);
        if (username == null) {
            return null;
        }
        return userRepository.findByUsername(username).orElse(null);
    }

    private String currentRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(role -> role.startsWith("ROLE_"))
                .map(role -> role.substring(5))
                .findFirst()
                .orElse(null);
    }

    private String extractUsername(String requestBody) {
        if (requestBody == null) {
            return null;
        }
        Matcher matcher = USERNAME_JSON.matcher(requestBody);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String extractError(String responseBody, int statusCode) {
        if (responseBody != null) {
            Matcher matcher = Pattern.compile("\"message\"\\s*:\\s*\"(.*?)\"").matcher(responseBody);
            if (matcher.find()) {
                return AuditLogSanitizer.truncate(matcher.group(1));
            }
        }
        return "HTTP " + statusCode;
    }

    static String resolveAction(String method, String endpoint) {
        String path = endpoint == null ? "" : endpoint;
        if (path.endsWith("/auth/login")) return "LOGIN";
        if (path.endsWith("/auth/logout")) return "LOGOUT";
        if (path.endsWith("/auth/refresh")) return "REFRESH";
        if (path.contains("/export")) return "EXPORT";
        if (path.contains("/status")) return "STATUS_CHANGE";
        return switch (method == null ? "" : method.toUpperCase(Locale.ROOT)) {
            case "GET" -> "READ";
            case "POST" -> "CREATE";
            case "PUT", "PATCH" -> "UPDATE";
            case "DELETE" -> "DELETE";
            default -> "OTHER";
        };
    }
}
