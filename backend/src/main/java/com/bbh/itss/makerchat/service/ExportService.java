package com.bbh.itss.makerchat.service;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import com.bbh.itss.makerchat.dto.ExportDataTable;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.repository.EventRepository;

import static org.apache.poi.ss.usermodel.BorderStyle.THIN;
import static org.apache.poi.ss.usermodel.CellType.*;
import static org.apache.poi.ss.usermodel.CellType.NUMERIC;
import static org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND;
import static org.apache.poi.ss.usermodel.IndexedColors.GREY_25_PERCENT;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {

    private final EventRepository eventRepository;
    private final ObjectMapper objectMapper;

    /**
     * Supports both stored response formats:
     *  - KDB / FX:   {"dataTable":[{...},{...}], "columns":["a","b"], "executedSql":"...", ...}
     *  - IDF / FA:   [{...},{...}]
     */
    public ExportDataTable getExportDataForEvent(long eventId) {
        Event event = eventRepository.findById(eventId).orElseThrow(() -> new EntityNotFoundException("Event not found: " +
                eventId));

        String responseMessage = event.getResponseMessage();
        if (responseMessage == null || responseMessage.isBlank()) {
            throw new IllegalStateException("No response message for event: " + eventId);
        }

        List<Map<String, String>> results;
        List<String> headers = new ArrayList<>();

        try {
            JsonNode node = objectMapper.readTree(responseMessage);
            if (node.isArray()) {
                results = objectMapper.convertValue(node, new TypeReference<>() {});
            } else if (node.isObject() && node.has("dataTable") && node.get("dataTable").isArray()) {
                results = objectMapper.convertValue(node.get("dataTable"), new TypeReference<>() {});
                JsonNode columns = node.get("columns");
                if (columns != null && columns.isArray()) {
                    List<String> columnList = objectMapper.convertValue(columns, new TypeReference<>() {});
                    if (columnList != null) {
                        headers.addAll(columnList);
                    }
                }
            } else {
                throw new IllegalStateException("Response message does not contain tabular data for event: " + eventId);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse response message for event: " + eventId, e);
        }

        if (results == null) {
            results = List.of();
        }

        // fall back to the keys of the first row when the response carries no column list
        if (headers.isEmpty() && !results.isEmpty()) {
            headers.addAll(results.get(0).keySet());
        }

        if (headers.isEmpty()) {
            throw new IllegalStateException("No data to export for event: " + eventId);
        }

        final List<String> finalHeaders = headers;
        List<List<Object>> rows = results.stream()
                .map(row -> finalHeaders.stream()
                        .map(header -> (Object) row.get(header))
                        .collect(Collectors.toList()))
                .collect(Collectors.toList());
        ExportDataTable table = new ExportDataTable();
        table.setHeaders(headers);
        table.setRows(rows);
        return table;

    }

    public byte[] exportCsv(long eventId) throws Exception {
        ExportDataTable table = getExportDataForEvent(eventId);
        StringBuilder sb = new StringBuilder();

        List<String> headers = table.getHeaders();
        sb.append(headers.stream()
                .map(this::escapeCsv)
                .collect(Collectors.joining(",")));
        sb.append("\r\n");
        for (List<Object> row : table.getRows()) {
            sb.append(row.stream()
                    .map(v -> escapeCsv(v != null ? v.toString() : ""))
                    .collect(Collectors.joining(",")));
            sb.append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        boolean mustQuote = value.contains(",")
                || value.contains("\"")
                || value.contains(";")
                || value.contains("\r")
                || value.contains("\n")
                || value.startsWith(" ") || value.endsWith(" ");
        String escaped = value.replace("\"", "\"\"");
        return mustQuote ? "\"" + escaped + "\"" : escaped;
    }

    public byte[] generateWorkbook(long eventId) throws Exception {

        ExportDataTable table = getExportDataForEvent(eventId);
        try (SXSSFWorkbook wb = new SXSSFWorkbook(500)) {
            wb.setCompressTempFiles(true);
            CreationHelper creationHelper = wb.getCreationHelper();
            Sheet sheet = wb.createSheet("Data");

            // ----- Styles -----
            CellStyle headerStyle = wb.createCellStyle();
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(SOLID_FOREGROUND);
            headerStyle.setBorderBottom(THIN);

            CellStyle dateStyle = wb.createCellStyle();
            short df = creationHelper.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss");
            dateStyle.setDataFormat(df);

            CellStyle numberStyle = wb.createCellStyle();
            numberStyle.setDataFormat(creationHelper.createDataFormat().getFormat("#,##0.00"));

            // ----- Header row -----
            Row header = sheet.createRow(0);
            List<String> headers = table.getHeaders();
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = header.createCell(c, STRING);
                cell.setCellValue(headers.get(c) != null ? headers.get(c) : "");
                cell.setCellStyle(headerStyle);
            }

            // ----- Data rows -----
            List<List<Object>> rows = table.getRows();
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                List<Object> values = rows.get(r);
                for (int c = 0; c < headers.size(); c++) {
                    Object v = (c < values.size()) ? values.get(c) : null;
                    writeCell(row, c, v, dateStyle, numberStyle);
                }
            }

            // ----- Auto-size columns -----
            for (int c = 0; c < headers.size(); c++) {
                try {
                    sheet.autoSizeColumn(c);
                } catch (Exception ignored) {
                    //
                }
            }

            // ----- Output -----
            ByteArrayOutputStream bos = new ByteArrayOutputStream(64 * 1024);
            wb.write(bos);
            wb.dispose();
            return bos.toByteArray();

        }
    }

    private static void writeCell(Row row, int col, Object value, CellStyle dateStyle, CellStyle numberStyle) throws Exception {
        Cell cell;
        if (value == null) {
            row.createCell(col, BLANK);
            return;
        }

        if (value instanceof Number) {
            cell = row.createCell(col, NUMERIC);
            cell.setCellValue(((Number) value).doubleValue());
            if (numberStyle != null) cell.setCellStyle(numberStyle);
            return;
        } else if (value instanceof Boolean) {
            cell = row.createCell(col, BOOLEAN);
            cell.setCellValue((Boolean) value);
            return;
        } else if (value instanceof Date) {
            cell = row.createCell(col, NUMERIC);
            cell.setCellValue((Date) value);
            if (dateStyle != null) cell.setCellStyle(dateStyle);
            return;
        }

        String s = String.valueOf(value);

        // Try number parsing
        try {
            String norm = s.replace(",", "");

            // Optional guard against extremely large inputs
            if (norm.length() <= 64) {
                ParsePosition pos = new ParsePosition(0);
                Number n = NumberFormat.getInstance(Locale.ROOT).parse(norm, pos);

                // Only accept if the whole string was parsed
                if (n != null && pos.getIndex() == norm.length()) {
                    double d = n.doubleValue();
                    cell = row.createCell(col, NUMERIC);
                    cell.setCellValue(d);
                    if (numberStyle != null) cell.setCellStyle(numberStyle);
                    return;
                }
            }
        } catch (Exception e) {
            throw new Exception(e);
        }

        // Try date parsing (ISO or common formats)
        Date date = tryParseDate(s);
        if (date != null) {
            cell = row.createCell(col, NUMERIC);
            cell.setCellValue(date);
            if (dateStyle != null) cell.setCellStyle(dateStyle);
            return;
        }

        // Fallback: plain string
        cell = row.createCell(col, STRING);
        cell.setCellValue(s);
    }

    private static Date tryParseDate(String text) {
        // ISO-8601
        try {
            Instant inst = Instant.parse(text);
            return Date.from(inst);
        } catch (DateTimeParseException ignored) {
        }

        // Local date/time patterns
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
        };
        for (String p : patterns) {
            try {
                return new SimpleDateFormat(p).parse(text);
            } catch (ParseException ignored) {
            }
        }
        return null;
    }

    public String timeStamp() {
        java.time.LocalDateTime d = java.time.LocalDateTime.now();
        return "%04d%02d%02d-%02d%02d%02d".formatted(
                d.getYear(), d.getMonthValue(), d.getDayOfMonth(),
                d.getHour(), d.getMinute(), d.getSecond());
    }

    public String safeFileBase(String name) {
        // keep alnum, underscore, hyphen; remove spaces and pluses explicitly; trim leftover dots/hyphens
        String base = (name == null || name.isBlank() ? "export" : name);
        base = base.replace('+', ' ')                // turn '+' into space first (common from UI)
                .trim()
                .replaceAll("[^\\w-]+", "");      // keep [A-Za-z0-9_ -], but we removed spaces above
        if (base.isEmpty()) base = "export";
        return base;
    }

    public String getContentDisposition(String filenameBase, String dispotion) {
        String filename = safeFileBase(filenameBase) + "-" + timeStamp() + dispotion;
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encoded;
    }

}
