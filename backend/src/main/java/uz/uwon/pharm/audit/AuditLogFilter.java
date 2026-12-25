package uz.uwon.pharm.audit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class AuditLogFilter extends OncePerRequestFilter {

    private final AuditLogService auditLogService;
    private final AuditSnapshotService auditSnapshotService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("1".equals(request.getHeader(AuditSnapshotService.INTERNAL_HEADER))) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/v1/")) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (path.startsWith("/api/v1/files/")) {
            return true;
        }
        if (path.startsWith("/api/v1/audit-logs")) {
            return true;
        }
        return "GET".equalsIgnoreCase(request.getMethod()) && "/api/v1/auth/me".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        ContentCachingRequestWrapper requestWrapper = request instanceof ContentCachingRequestWrapper cachedRequest
                ? cachedRequest
                : new ContentCachingRequestWrapper(request, 8192);
        ContentCachingResponseWrapper responseWrapper = response instanceof ContentCachingResponseWrapper cachedResponse
                ? cachedResponse
                : new ContentCachingResponseWrapper(response);

        String method = request.getMethod();
        boolean snapshot = auditSnapshotService.shouldSnapshot(method);
        String oldValue = null;
        if (snapshot && !"POST".equalsIgnoreCase(method)) {
            oldValue = auditSnapshotService.snapshot(request);
        }

        long started = System.currentTimeMillis();
        try {
            filterChain.doFilter(requestWrapper, responseWrapper);
        } finally {
            String requestBody = readBody(requestWrapper.getContentAsByteArray(), requestWrapper.getCharacterEncoding(), request.getContentType());
            String responseBody = readBody(responseWrapper.getContentAsByteArray(), responseWrapper.getCharacterEncoding(), responseWrapper.getContentType());
            String newValue = null;
            if (snapshot && responseWrapper.getStatus() < 400) {
                if ("DELETE".equalsIgnoreCase(method)) {
                    String after = auditSnapshotService.snapshot(request);
                    newValue = after != null ? after : "{\"deleted\":true}";
                } else if ("POST".equalsIgnoreCase(method)) {
                    newValue = auditSnapshotService.snapshotAfterCreate(request, responseBody);
                    if (newValue == null) {
                        newValue = AuditLogSanitizer.body(requestBody);
                    }
                } else {
                    newValue = auditSnapshotService.snapshot(request);
                    if (newValue == null) {
                        newValue = AuditLogSanitizer.body(requestBody);
                    }
                }
            } else if (snapshot && !"POST".equalsIgnoreCase(method)) {
                newValue = AuditLogSanitizer.body(requestBody);
            }
            auditLogService.record(
                    method,
                    request.getRequestURI(),
                    request.getQueryString(),
                    clientIp(request),
                    request.getHeader("User-Agent"),
                    request.getHeader("X-Session-Id"),
                    request.getHeader("X-Device-Id"),
                    responseWrapper.getStatus(),
                    System.currentTimeMillis() - started,
                    requestBody,
                    responseBody,
                    oldValue,
                    newValue
            );
            responseWrapper.copyBodyToResponse();
        }
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private String readBody(byte[] bytes, String encoding, String contentType) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/")) {
            return "[multipart]";
        }
        Charset charset = StandardCharsets.UTF_8;
        if (encoding != null && !encoding.isBlank()) {
            try {
                charset = Charset.forName(encoding);
            } catch (Exception ignored) {
                charset = StandardCharsets.UTF_8;
            }
        }
        return new String(bytes, charset);
    }
}
