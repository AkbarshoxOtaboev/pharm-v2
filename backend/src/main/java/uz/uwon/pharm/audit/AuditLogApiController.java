package uz.uwon.pharm.audit;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import uz.uwon.pharm.common.ApiResponse;
import uz.uwon.pharm.common.PageMeta;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Audit logs")
public class AuditLogApiController {

    private final AuditLogService auditLogService;

    @Value("${app.audit.retention-days:90}")
    private int retentionDays;

    @GetMapping
    public ApiResponse<List<AuditLogResponse>> list(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) String endpoint,
            @RequestParam(required = false) String ipAddress,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        Page<AuditLogResponse> result = auditLogService.search(
                username, httpMethod, endpoint, ipAddress, action, success, fromDate, toDate, page, size
        );
        return ApiResponse.ok(result.getContent(), PageMeta.from(result));
    }

    @GetMapping("/retention")
    public ApiResponse<Map<String, Integer>> retention() {
        return ApiResponse.ok(Map.of("retentionDays", retentionDays));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) String endpoint,
            @RequestParam(required = false) String ipAddress,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate
    ) {
        byte[] content = auditLogService.exportExcel(
                username, httpMethod, endpoint, ipAddress, action, success, fromDate, toDate
        );
        String filename = "audit-logs.xlsx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }

    @GetMapping("/{id}")
    public ApiResponse<AuditLogResponse> detail(@PathVariable Long id) {
        return ApiResponse.ok(auditLogService.get(id));
    }
}
