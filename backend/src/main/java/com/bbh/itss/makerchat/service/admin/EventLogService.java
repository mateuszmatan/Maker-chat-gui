package com.bbh.itss.makerchat.service.admin;

import static com.bbh.itss.makerchat.service.admin.EventPath.millis;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Bucket;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventDetails;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.EventRow;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Hop;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Metrics;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PageResult;
import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.entity.service.BackendServiceType;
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
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class EventLogService {
    static final int MAX_METRIC_EVENTS = 100_000;
    static final int MAX_DETAIL_ROWS = 50;
    static final int MAX_FAILURE_LENGTH = 200;
    private static final int RECENT_FAILURES = 5;

    private static final String SELECT = "select e.EVENT_ID, u.USER_LAN_ID, e.REQUEST_TIMESTAMP,"
            + " to_char(substr(e.REQUEST_MESSAGE, 1, 30)), g.DOMAIN_ID,"
            + " case when to_char(substr(e.RESPONSE_MESSAGE, 1, 1)) in ('{', '[') then to_char(substr(e.RESPONSE_MESSAGE, 1, 1))"
            + " else to_char(substr(e.RESPONSE_MESSAGE, 1, " + MAX_FAILURE_LENGTH + ")) end,"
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

    private static final String[][] SERVICE_FIELDS = {{"executedSql", "sql"}, {"executedKdbSql", "executedKdbSql"},
            {"durationMs", EventPath.SERVICE_DURATION}, {"traceId", "traceId"}};

    public record Filter(String lanId, String prompt, LocalDate from, LocalDate to, boolean failedOnly) {}

    private record Raw(EventRow row, Long aiMs, Long backendMs) {}

    @PersistenceContext
    private EntityManager em;

    private final BackendServiceRegistry registry;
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
        String response = e.getResponseMessage();
        boolean prepared = e.getFinalSparql() != null;
        String backend = Optional.ofNullable(e.getBackendServiceName())
                .orElseGet(() -> prepared ? null : registry.labelFor(domainId, BackendServiceType.SQL));

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("eventId", e.getEventId());
        metadata.put("requestId", e.getRequestId());
        metadata.put("sessionId", e.getSessionId());
        metadata.put("lanId", lanId);
        metadata.put("domainId", domainId);
        metadata.put("chatGroupId", e.getChatGroup() == null ? null : e.getChatGroup().getGroupId());
        metadata.put("promptVersion", e.getActiveConfigVersion());

        List<Hop> path = EventPath.of(e, backend != null && !prepared, metadata,
                isDataTable(response) ? tableDetails(e.getSqlExecuted(), response) : Map.of());
        return new EventDetails(new EventRow(e.getEventId(), lanId, e.getRequestTimestamp(), promptStart(e.getRequestMessage()),
                domainId, !isDataTable(response), millis(e.getRequestTimestamp(), e.getResponseTimestamp()), failure(response)),
                EventPath.stages(path, backend), EventPath.participants(path, backend), path);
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
            LocalDateTime requested = toLocalDateTime(r[2]);
            return new Raw(new EventRow(toLong(r[0]), (String) r[1], requested, (String) r[3], toLong(r[4]),
                    !isDataTable((String) r[5]), millis(requested, toLocalDateTime(r[6])), failure((String) r[5])),
                    millis(toLocalDateTime(r[7]), toLocalDateTime(r[8])), millis(toLocalDateTime(r[9]), toLocalDateTime(r[10])));
        }).toList();
    }

    private static Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        return value == null ? null : value instanceof Timestamp t ? t.toLocalDateTime()
                : LocalDateTime.from((TemporalAccessor) value);
    }

    static boolean isDataTable(String response) {
        return response != null && (response.startsWith("{") || response.startsWith("["));
    }

    static String failure(String response) {
        return response == null || isDataTable(response) ? null
                : response.substring(0, Math.min(MAX_FAILURE_LENGTH, response.length()));
    }

    private static String promptStart(String prompt) {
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

    static <T> long p95(List<T> events, Function<T, Long> duration) {
        List<Long> sorted = events.stream().map(duration).filter(Objects::nonNull).sorted(Comparator.naturalOrder()).toList();
        return sorted.isEmpty() ? 0 : sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }

    private Map<String, Object> tableDetails(String executedSql, String response) {
        Map<String, Object> map = EventPath.details("sql", executedSql);
        try {
            JsonNode json = objectMapper.readTree(response);
            JsonNode rows = json.isArray() ? json : json.get("dataTable");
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
                for (String[] field : SERVICE_FIELDS) {
                    JsonNode value = json.get(field[0]);
                    if (value != null && !value.isNull()) {
                        map.put(field[1], value.isNumber() ? value.asLong() : value.asText());
                    }
                }
            }
        } catch (Exception ex) {
            map.put("raw", response);
        }
        return map;
    }
}
