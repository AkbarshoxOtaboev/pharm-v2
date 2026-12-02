package uz.uwon.pharm.auth;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * JWT blacklist. Redis bo'lsa undan, aks holda in-memory.
 */
@Component
public class TokenBlacklist {

    private static final Logger log = LoggerFactory.getLogger(TokenBlacklist.class);
    private static final String PREFIX = "blacklist:";

    private final ConcurrentHashMap<String, Long> memoryStore = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private RedisTemplate<String, Object> redisTemplate;

    @PostConstruct
    public void init() {
        if (redisTemplate != null) {
            log.info("TokenBlacklist initialized with Redis");
        } else {
            log.warn("TokenBlacklist initialized with in-memory fallback (RedisTemplate not available)");
        }
    }

    public void add(String token, long expirationMillis) {
        if (expirationMillis <= 0) {
            return;
        }
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(PREFIX + token, "1", expirationMillis, TimeUnit.MILLISECONDS);
                return;
            } catch (Exception e) {
                log.warn("Redis blacklist add failed, falling back to in-memory: {}", e.getMessage());
            }
        }
        memoryStore.put(token, System.currentTimeMillis() + expirationMillis);
    }

    public boolean isBlacklisted(String token) {
        if (redisTemplate != null) {
            try {
                return Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + token));
            } catch (Exception e) {
                log.warn("Redis blacklist check failed, falling back to in-memory: {}", e.getMessage());
            }
        }
        Long expiry = memoryStore.get(token);
        if (expiry == null) {
            return false;
        }
        if (expiry < System.currentTimeMillis()) {
            memoryStore.remove(token);
            return false;
        }
        return true;
    }
}
