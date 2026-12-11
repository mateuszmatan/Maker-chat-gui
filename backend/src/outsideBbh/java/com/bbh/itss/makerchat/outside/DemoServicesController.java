package com.bbh.itss.makerchat.outside;

import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

import com.bbh.itss.makerchat.dto.ai.AIRequest;
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse;
import io.swagger.v3.oas.annotations.Hidden;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Hidden
@RestController
@Profile("outside")
@RequestMapping("/outside")
public class DemoServicesController {
    static final String VOLUME_SQL = "SELECT currency_pair, SUM(notional_usd) AS volume_usd, COUNT(*) AS trades"
            + " FROM fx_trades WHERE trade_date >= '2026-01-01' GROUP BY currency_pair ORDER BY volume_usd DESC";
    static final String VOLUME_KDB_SQL = "select volume_usd:sum notional_usd, trades:count i by currency_pair"
            + " from fx_trades where trade_date>=2026.01.01";
    static final String UNKNOWN_COLUMN_SQL = "SELECT settlement_desk FROM fx_trades WHERE trade_date >= '2026-01-01'";
    static final String UNKNOWN_COLUMN_ERROR = "kdb error: settlement_desk (unknown column)";
    static final List<String> VOLUME_COLUMNS = List.of("currency_pair", "volume_usd", "trades");
    static final List<Map<String, String>> VOLUME_ROWS = List.of(
            Map.of("currency_pair", "EUR/USD", "volume_usd", "1284500000", "trades", "412"),
            Map.of("currency_pair", "USD/JPY", "volume_usd", "902300000", "trades", "301"),
            Map.of("currency_pair", "GBP/USD", "volume_usd", "655100000", "trades", "198"),
            Map.of("currency_pair", "USD/CHF", "volume_usd", "214900000", "trades", "77"));

    @Value("${outside.latency.ai-lab:700ms}")
    private Duration aiLabLatency;

    @Value("${outside.latency.data-service:80ms}")
    private Duration dataServiceLatency;

    @PostMapping("/ai-lab")
    public Map<String, Map<String, String>> generateSql(@RequestBody AIRequest request) throws InterruptedException {
        String prompt = request.getParams().getPrompt().toLowerCase(Locale.ROOT);
        Thread.sleep(aiLabLatency.toMillis());
        if (prompt.contains("outage")) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "The demo AI Lab is switched off for this prompt");
        }
        String answer = prompt.contains("delete") ? "REJECT_AT_LLM_NO_DATA_MUTATION"
                : prompt.contains("desk") ? UNKNOWN_COLUMN_SQL : VOLUME_SQL;
        return Map.of("result", Map.of("sql", answer));
    }

    @PostMapping("/kdb/query")
    public ResponseEntity<KdbResponse> executeSql(@RequestBody String sql,
                                                  @RequestHeader(value = "X-Request-Id", required = false) String requestId)
            throws InterruptedException {
        long started = System.nanoTime();
        Thread.sleep(dataServiceLatency.toMillis());
        long elapsedMillis = NANOSECONDS.toMillis(System.nanoTime() - started);
        if (sql.contains("settlement_desk")) {
            return ResponseEntity.status(INTERNAL_SERVER_ERROR).body(KdbResponse.builder()
                    .executedSql(sql).error(UNKNOWN_COLUMN_ERROR).traceId(requestId).durationMs(elapsedMillis).rowCount(0L).build());
        }
        return ResponseEntity.ok(volumeResponse(sql, requestId, elapsedMillis));
    }

    @GetMapping("/idf/sensitive-data")
    public Set<String> sensitiveData() {
        return Set.of();
    }

    static KdbResponse volumeResponse(String sql, String requestId, long durationMs) {
        return KdbResponse.builder().columns(VOLUME_COLUMNS).dataTable(VOLUME_ROWS).executedSql(sql)
                .executedKdbSql(VOLUME_KDB_SQL).traceId(requestId).durationMs(durationMs)
                .rowCount((long) VOLUME_ROWS.size()).build();
    }
}
