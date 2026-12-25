package uz.uwon.pharm.audit;

import jakarta.persistence.*;
import lombok.*;
import uz.uwon.pharm.utils.TableName;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = TableName.AUDIT_LOGS)
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    @Column(length = 255)
    private String username;

    @Column(length = 255)
    private String fullName;

    @Column(length = 50)
    private String role;

    @Column(nullable = false, length = 10)
    private String httpMethod;

    @Column(nullable = false, length = 500)
    private String endpoint;

    @Column(length = 1000)
    private String queryString;

    @Column(length = 64)
    private String ipAddress;

    @Column(length = 500)
    private String userAgent;

    private Integer statusCode;

    private Long durationMs;

    private Boolean success;

    @Column(length = 50)
    private String action;

    @Column(columnDefinition = "text")
    private String requestBody;

    @Column(length = 1000)
    private String errorMessage;

    @Column(length = 64)
    private String sessionId;

    @Column(length = 64)
    private String deviceId;

    @Column(columnDefinition = "text")
    private String oldValue;

    @Column(columnDefinition = "text")
    private String newValue;

    private LocalDateTime createdAt;
}
