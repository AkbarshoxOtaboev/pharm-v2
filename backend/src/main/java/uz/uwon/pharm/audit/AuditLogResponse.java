package uz.uwon.pharm.audit;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AuditLogResponse {
    private Long id;
    private Long userId;
    private String username;
    private String fullName;
    private String role;
    private String httpMethod;
    private String endpoint;
    private String queryString;
    private String ipAddress;
    private String userAgent;
    private Integer statusCode;
    private Long durationMs;
    private Boolean success;
    private String action;
    private String requestBody;
    private String errorMessage;
    private String sessionId;
    private String deviceId;
    private String oldValue;
    private String newValue;
    private LocalDateTime createdAt;

    public static AuditLogResponse from(AuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .userId(log.getUserId())
                .username(log.getUsername())
                .fullName(log.getFullName())
                .role(log.getRole())
                .httpMethod(log.getHttpMethod())
                .endpoint(log.getEndpoint())
                .queryString(log.getQueryString())
                .ipAddress(log.getIpAddress())
                .userAgent(log.getUserAgent())
                .statusCode(log.getStatusCode())
                .durationMs(log.getDurationMs())
                .success(log.getSuccess())
                .action(log.getAction())
                .requestBody(log.getRequestBody())
                .errorMessage(log.getErrorMessage())
                .sessionId(log.getSessionId())
                .deviceId(log.getDeviceId())
                .oldValue(log.getOldValue())
                .newValue(log.getNewValue())
                .createdAt(log.getCreatedAt())
                .build();
    }
}
