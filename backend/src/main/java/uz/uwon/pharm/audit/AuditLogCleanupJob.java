package uz.uwon.pharm.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuditLogCleanupJob {

    private final AuditLogRepository auditLogRepository;

    @Value("${app.audit.retention-days:90}")
    private int retentionDays;

    @Scheduled(cron = "0 20 3 * * *")
    @Transactional
    public void cleanup() {
        if (retentionDays <= 0) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        int deleted = auditLogRepository.deleteByCreatedAtBefore(cutoff);
        if (deleted > 0) {
            log.info("Audit log tozalandi: {} ta yozuv, {} kundan eski", deleted, retentionDays);
        }
    }
}
