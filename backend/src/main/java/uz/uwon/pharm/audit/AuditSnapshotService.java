package uz.uwon.pharm.audit;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class AuditSnapshotService {

    public static final String INTERNAL_HEADER = "X-Audit-Internal";

    private static final Pattern RESOURCE_PATH = Pattern.compile(
            "^/api/v1/(orders|users|customers|products|categories|store|inventory|courier-stock)/([^/]+)"
    );
    private static final Pattern RESPONSE_ID = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");
    private static final Pattern STORE_ID_QUERY = Pattern.compile("(?:^|&)storeId=(\\d+)");

    private final RestClient restClient;
    private final int serverPort;

    public AuditSnapshotService(@Value("${server.port:8080}") int serverPort) {
        this.serverPort = serverPort;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean shouldSnapshot(String method) {
        if (method == null) {
            return false;
        }
        String value = method.toUpperCase(Locale.ROOT);
        return value.equals("PUT") || value.equals("PATCH") || value.equals("DELETE") || value.equals("POST");
    }

    public String snapshot(HttpServletRequest request) {
        return snapshot(request, snapshotPath(request.getRequestURI(), request.getQueryString()));
    }

    public String snapshotAfterCreate(HttpServletRequest request, String responseBody) {
        String path = snapshotPath(request.getRequestURI(), request.getQueryString());
        if (path == null) {
            path = createdPath(request.getRequestURI(), responseBody);
        }
        return snapshot(request, path);
    }

    public String snapshot(HttpServletRequest request, String path) {
        if (path == null) {
            return null;
        }
        try {
            String body = restClient.get()
                    .uri("http://127.0.0.1:" + serverPort + path)
                    .header(INTERNAL_HEADER, "1")
                    .headers(headers -> {
                        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
                        if (authorization != null) {
                            headers.set(HttpHeaders.AUTHORIZATION, authorization);
                        }
                    })
                    .retrieve()
                    .body(String.class);
            return AuditLogSanitizer.body(body);
        } catch (Exception ex) {
            log.debug("Audit snapshot olinmadi {}: {}", path, ex.getMessage());
            return null;
        }
    }

    String snapshotPath(String endpoint, String queryString) {
        if (endpoint == null) {
            return null;
        }
        if (endpoint.equals("/api/v1/store/arrival") && queryString != null) {
            Matcher storeId = STORE_ID_QUERY.matcher(queryString);
            if (storeId.find()) {
                return "/api/v1/store/" + storeId.group(1);
            }
        }
        Matcher matcher = RESOURCE_PATH.matcher(endpoint);
        if (!matcher.find()) {
            return null;
        }
        String resource = matcher.group(1);
        String id = matcher.group(2);
        if (id.equals("export") || id.equals("page") || id.equals("history") || id.equals("couriers")
                || id.equals("statistics") || id.equals("check-username") || id.equals("transfer")
                || id.equals("return") || id.equals("summary") || id.equals("arrival") || id.equals("in-stock")
                || id.equals("search") || id.equals("sales-summary") || id.equals("sales-page")
                || id.equals("check-phone") || id.equals("stock-report")) {
            return null;
        }
        return "/api/v1/" + resource + "/" + id;
    }

    private String createdPath(String endpoint, String responseBody) {
        if (endpoint == null || responseBody == null) {
            return null;
        }
        Matcher matcher = Pattern.compile("^/api/v1/(orders|users|customers|products|categories|store|inventory|courier-stock)/?$")
                .matcher(endpoint);
        if (!matcher.matches()) {
            return null;
        }
        Matcher id = RESPONSE_ID.matcher(responseBody);
        if (!id.find()) {
            return null;
        }
        return "/api/v1/" + matcher.group(1) + "/" + id.group(1);
    }
}
