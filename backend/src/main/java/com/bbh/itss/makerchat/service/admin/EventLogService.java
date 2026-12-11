package com.bbh.itss.makerchat.service.admin;

import static java.time.temporal.ChronoUnit.MILLIS;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.config.BackendProperties;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Bucket;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventDetails;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventRow;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Metrics;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PageResult;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Stage;
import com.bbh.itss.makerchat.entity.Event;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read side of the audit table FCT_EVENT_LOG: the GPM event list, the stage pipeline of one event and the
 * prompt metrics. An event counts as failed when its final response is not a JSON data table.
 */
@Service
@RequiredArgsConstructor
public class EventLogService {

    static final int MAX_METRIC_EVENTS = 100_000;
    static final int MAX_DETAIL_ROWS = 50;
    private static final int RECENT_FAILURES = 5;

    // Native SQL on purpose: HQL refuses substr()/lower() on CLOB columns, plain SQL runs on Oracle and on H2 alike.
    private static final String SELECT = "select e.EVENT_ID, u.USER_LAN_ID, e.REQUEST_TIMESTAMP,"
            + " to_char(substr(e.REQUEST_MESSAGE, 1, 30)), g.DOMAIN_ID, to_char(substr(e.RESPONSE_MESSAGE, 1, 1)),"
            + " e.RESPONSE_TIMESTAMP, e.REQUEST_TO_LLM_TIMESTAMP, e.RESPONSE_FROM_LLM_TIMESTAMP,"
            + " e.SQL_EXECUTION_TIMESTAMP, e.SQL_RESPONSE_TIMESTAMP";
    private static final String FROM = " from FCT_EVENT_LOG e left join DIM_CHAT_GROUP g on g.GROUP_ID = e.GROUP_ID"
            + " left join DIM_USER_PROFILE u on u.USER_ID = e.USER_ID"
            + " where e.REQUEST_TIMESTAMP >= :fromTs and e.REQUEST_TIMESTAMP < :toTs";
    private static final String BY_LAN_ID = " and upper(u.USER_LAN_ID) like :lanId";
    private static final String BY_PROMPT = " and lower(e.REQUEST_MESSAGE) like :prompt";
    private static final String FAILED = " and (e.RESPONSE_MESSAGE is null"
            + " or to_char(substr(e.RESPONSE_MESSAGE, 1, 1)) not in ('{', '['))";
    private static final Map<String, String> SORTS = Map.of(
            "eventId", "e.EVENT_ID", "lanId", "u.USER_LAN_ID", "requestTimestamp", "e.REQUEST_TIMESTAMP",
            "domainId", "g.DOMAIN_ID", "promptStart", "to_char(substr(e.REQUEST_MESSAGE, 1, 30))",
            "durationMs", "(e.RESPONSE_TIMESTAMP - e.REQUEST_TIMESTAMP)");

    /** KdbResponse fields shown on the data service stage, as {json field, name in the details}. */
    private static final String[][] SERVICE_FIELDS = {{"executedSql", "sql"}, {"executedKdbSql", "executedKdbSql"},
            {"durationMs", "serviceDurationMs"}, {"traceId", "traceId"}};

    /** Search criteria of the event list; null values mean "any". */
    public record Filter(String lanId, String prompt, LocalDate from, LocalDate to, boolean failedOnly) {}

    private record Raw(EventRow row, Long aiMs, Long backendMs) {}

    @PersistenceContext
    private EntityManager em;

    private final BackendProperties backends;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public PageResult<EventRow> search(Filter filter, int page, int size, String sort, boolean descending) {
        String order = " order by " + SORTS.getOrDefault(Objects.toString(sort, ""), "e.REQUEST_TIMESTAMP") + (descending ? " desc" : " asc")
                + ", e.EVENT_ID desc";
        List<EventRow> rows = rows(query(SELECT, filter, order).setFirstResult(Math.max(page, 0) * size).setMaxResults(size))
                .stream().map(Raw::row).toList();
        return new PageResult<>(rows, ((Number) query("select count(*)", filter, "").getSingleResult()).longValue());
    }

    @Transactional(readOnly = true)
    public Metrics metrics(LocalDate from, LocalDate to) {
        List<Raw> events = rows(query(SELECT, new Filter(null, null, from, to, false),
                " order by e.REQUEST_TIMESTAMP desc, e.EVENT_ID desc").setMaxResults(MAX_METRIC_EVENTS));
        return new Metrics(bucket("total", events),
                buckets(events, r -> r.row().requestTimestamp().toLocalDate().toString()),
                buckets(events, r -> Objects.toString(r.row().lanId(), "unknown")),
                buckets(events, r -> Objects.toString(r.row().domainId(), "unknown")),
                p95(events, Raw::aiMs), p95(events, Raw::backendMs),
                events.stream().map(Raw::row).filter(EventRow::failed).limit(RECENT_FAILURES).toList());
    }

    @Transactional(readOnly = true)
    public EventDetails details(Long eventId) {
        Event e = em.find(Event.class, eventId);
        if (e == null) {
            throw new ResponseStatusException(NOT_FOUND, "Event " + eventId + " not found");
        }
        Long domainId = e.getChatGroup() == null ? null : e.getChatGroup().getDomainId();
        String lanId = em.createQuery("select u.userLanId from UserProfile u where u.userId = :id", String.class)
                .setParameter("id", e.getUserId()).getResultStream().findFirst().orElse(null);
        String llm = e.getResponseFromLLM();
        String response = e.getResponseMessage();
        boolean sqlGenerated = llm != null && llm.toLowerCase(Locale.ROOT).contains("select");
        boolean succeeded = isData(response);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("eventId", e.getEventId());
        metadata.put("requestId", e.getRequestId());
        metadata.put("sessionId", e.getSessionId());
        metadata.put("lanId", lanId);
        metadata.put("domainId", domainId);
        metadata.put("chatGroupId", e.getChatGroup() == null ? null : e.getChatGroup().getGroupId());
        metadata.put("promptVersion", e.getActiveConfigVersion());
        Stage gui = new Stage("gui", "AIden GUI", "SUCCESS", e.getRequestTimestamp(),
                millis(e.getRequestTimestamp(), e.getRequestToLLMTimestamp()), null,
                details("metadata", metadata, "prompt", e.getRequestMessage()));

        Stage ai = new Stage("ai", "AI Lab", sqlGenerated ? "SUCCESS" : llm == null ? "FAILED" : "REJECTED",
                e.getRequestToLLMTimestamp(), millis(e.getRequestToLLMTimestamp(), e.getResponseFromLLMTimestamp()),
                sqlGenerated ? null : response, details("sql", llm));

        String backend = Objects.toString(backends.labelFor(domainId), "Data service");
        Stage data = new Stage("backend", backend, !sqlGenerated ? "SKIPPED" : succeeded ? "SUCCESS" : "FAILED",
                e.getSqlExecutionTimestamp(), millis(e.getSqlExecutionTimestamp(), e.getSqlResponseTimestamp()),
                sqlGenerated && !succeeded ? response : null,
                sqlGenerated ? dataDetails(Objects.toString(e.getSqlExecuted(), llm), succeeded ? response : null) : Map.of());

        return new EventDetails(new EventRow(e.getEventId(), lanId, e.getRequestTimestamp(), start(e.getRequestMessage()),
                domainId, !succeeded, millis(e.getRequestTimestamp(), e.getResponseTimestamp())), List.of(gui, ai, data));
    }

    private Query query(String select, Filter f, String order) {
        LocalDate to = f.to() == null ? LocalDate.now() : f.to();
        LocalDate from = f.from() == null ? to.minusDays(30) : f.from();
        boolean byLanId = StringUtils.hasText(f.lanId());
        boolean byPrompt = StringUtils.hasText(f.prompt());
        Query query = em.createNativeQuery(select + FROM + (byLanId ? BY_LAN_ID : "") + (byPrompt ? BY_PROMPT : "")
                        + (f.failedOnly() ? FAILED : "") + order)
                .setParameter("fromTs", from.atStartOfDay()).setParameter("toTs", to.plusDays(1).atStartOfDay());
        if (byLanId) {
            query.setParameter("lanId", "%" + f.lanId().trim().toUpperCase(Locale.ROOT) + "%");
        }
        if (byPrompt) {
            query.setParameter("prompt", "%" + f.prompt().trim().toLowerCase(Locale.ROOT) + "%");
        }
        return query;
    }

    @SuppressWarnings("unchecked")
    private static List<Raw> rows(Query query) {
        return ((List<Object[]>) query.getResultList()).stream().map(r -> {
            LocalDateTime requested = time(r[2]);
            return new Raw(new EventRow(number(r[0]), (String) r[1], requested, (String) r[3], number(r[4]),
                    !isData((String) r[5]), millis(requested, time(r[6]))),
                    millis(time(r[7]), time(r[8])), millis(time(r[9]), time(r[10])));
        }).toList();
    }

    /** Oracle returns NUMBER as BigDecimal, H2 as Long. */
    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static LocalDateTime time(Object value) {
        return value == null ? null : value instanceof Timestamp t ? t.toLocalDateTime()
                : LocalDateTime.from((TemporalAccessor) value);
    }

    private static boolean isData(String response) {
        return response != null && (response.startsWith("{") || response.startsWith("["));
    }

    private static Long millis(LocalDateTime from, LocalDateTime to) {
        return from == null || to == null ? null : MILLIS.between(from, to);
    }

    private static String start(String prompt) {
        return prompt == null ? null : prompt.substring(0, Math.min(30, prompt.length()));
    }

    private static List<Bucket> buckets(List<Raw> events, Function<Raw, String> key) {
        return events.stream().collect(Collectors.groupingBy(key, TreeMap::new, Collectors.toList()))
                .entrySet().stream().map(en -> bucket(en.getKey(), en.getValue())).toList();
    }

    private static Bucket bucket(String key, List<Raw> events) {
        long failures = events.stream().filter(r -> r.row().failed()).count();
        double pct = events.isEmpty() ? 0 : Math.round(failures * 1000.0 / events.size()) / 10.0;
        return new Bucket(key, events.size(), failures, pct, p95(events, r -> r.row().durationMs()));
    }

    /** 95th percentile (nearest rank) of the measured durations, 0 when nothing was measured. */
    static <T> long p95(List<T> events, Function<T, Long> duration) {
        List<Long> sorted = events.stream().map(duration).filter(Objects::nonNull).sorted(Comparator.naturalOrder()).toList();
        return sorted.isEmpty() ? 0 : sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }

    private static Map<String, Object> details(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (keysAndValues[i + 1] != null) {
                map.put((String) keysAndValues[i], keysAndValues[i + 1]);
            }
        }
        return map;
    }

    /** Executed SQL plus the returned table (KdbResponse JSON or a plain list of rows), cut to MAX_DETAIL_ROWS. */
    private Map<String, Object> dataDetails(String executedSql, String response) {
        Map<String, Object> map = details("sql", executedSql);
        try {
            JsonNode json = response == null ? null : objectMapper.readTree(response);
            JsonNode rows = json == null ? null : json.isArray() ? json : json.get("dataTable");
            if (rows != null && rows.isArray()) {
                List<String> columns = new ArrayList<>();
                JsonNode declared = json.get("columns");
                if (declared != null && declared.isArray()) {
                    declared.forEach(c -> columns.add(c.asText()));
                } else {
                    rows.path(0).fieldNames().forEachRemaining(columns::add);
                }
                map.put("columns", columns);
                map.put("rows", StreamSupport.stream(rows.spliterator(), false).limit(MAX_DETAIL_ROWS)
                        .map(row -> columns.stream().map(c -> row.path(c).asText("")).toList()).toList());
                map.put("totalRows", rows.size());
                for (String[] key : SERVICE_FIELDS) {
                    if (json.hasNonNull(key[0])) {
                        map.put(key[1], json.get(key[0]).asText());
                    }
                }
            }
        } catch (Exception ex) {
            map.put("raw", response);
        }
        return map;
    }
}
