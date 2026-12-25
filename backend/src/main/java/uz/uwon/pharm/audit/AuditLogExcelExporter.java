package uz.uwon.pharm.audit;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

final class AuditLogExcelExporter {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
    private static final String[] HEADERS = {
            "Sana", "Foydalanuvchi", "Login", "Rol", "Amal", "So'rov turi", "Endpoint",
            "IP", "Sessiya", "Qurilma", "Status", "Davomiylik (ms)", "Natija",
            "Oldingi qiymat", "Keyingi qiymat", "So'rov tanasi", "Xato"
    };

    private AuditLogExcelExporter() {
    }

    static byte[] build(List<AuditLog> rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Audit log");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            int index = 1;
            for (AuditLog log : rows) {
                Row row = sheet.createRow(index++);
                int col = 0;
                row.createCell(col++).setCellValue(log.getCreatedAt() == null ? "" : DATE_TIME.format(log.getCreatedAt()));
                row.createCell(col++).setCellValue(nvl(log.getFullName()));
                row.createCell(col++).setCellValue(nvl(log.getUsername()));
                row.createCell(col++).setCellValue(nvl(log.getRole()));
                row.createCell(col++).setCellValue(nvl(log.getAction()));
                row.createCell(col++).setCellValue(nvl(log.getHttpMethod()));
                row.createCell(col++).setCellValue(nvl(log.getEndpoint()));
                row.createCell(col++).setCellValue(nvl(log.getIpAddress()));
                row.createCell(col++).setCellValue(nvl(log.getSessionId()));
                row.createCell(col++).setCellValue(nvl(log.getDeviceId()));
                row.createCell(col++).setCellValue(log.getStatusCode() == null ? "" : String.valueOf(log.getStatusCode()));
                row.createCell(col++).setCellValue(log.getDurationMs() == null ? "" : String.valueOf(log.getDurationMs()));
                row.createCell(col++).setCellValue(Boolean.TRUE.equals(log.getSuccess()) ? "OK" : "XATO");
                row.createCell(col++).setCellValue(nvl(log.getOldValue()));
                row.createCell(col++).setCellValue(nvl(log.getNewValue()));
                row.createCell(col++).setCellValue(nvl(log.getRequestBody()));
                row.createCell(col).setCellValue(nvl(log.getErrorMessage()));
            }
            for (int i = 0; i < HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }
}
