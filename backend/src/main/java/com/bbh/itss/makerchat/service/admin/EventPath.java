package com.bbh.itss.makerchat.service.admin;

import static com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus.FAILED;
import static com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus.REJECTED;
import static com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus.SKIPPED;
import static com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus.SUCCESS;
import static com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus.UNKNOWN;
import static java.time.temporal.ChronoUnit.MILLIS;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Hop;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Participant;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Stage;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus;
import com.bbh.itss.makerchat.dto.results.ChatResultCode;
import com.bbh.itss.makerchat.entity.Event;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class EventPath {
    static final String GUI_STAGE = "gui";
    static final String AI_STAGE = "ai";
    static final String BACKEND_STAGE = "backend";
    static final String SERVICE_DURATION = "serviceDurationMs";
    static final String CONNECTION_DURATION = "connectionMs";

    private static final String USER = "user";
    private static final String BROWSER = "browser";
    private static final String SERVER = "server";
    private static final String AI_PROXY = "aiProxy";
    private static final String LLM = "llm";
    private static final String DATA_SERVICE = "dataService";
    private static final String DATABASE = "database";
    private static final String IDF = "idf";

    private static final String NOT_TIMED = "Not measured. The audit clock starts when the GUI server registers the event"
            + " and stops when it stores the answer.";
    private static final String INSIDE_AI_LAB = "Not visible from the GUI server. AI Lab does not report the time of its proxy"
            + " and of the model, so only the whole round trip is measured.";
    private static final String REPORTED_BY_DATA_SERVICE = "Reported by the data service. The time covers the translation"
            + " of the SQL, the database call and the mapping of the rows.";
    private static final String INSIDE_DATA_SERVICE = "Not visible from the GUI server. The log of the data service records"
            + " this step under the trace ID of the request.";
    private static final String NO_ANSWER_RECORDED = "No answer has been recorded for this request.";
    private static final String TIMED_WITH_PRECEDING_STEP = "Not measured separately. The time is part of the preceding step.";

    private final Event event;
    private final Map<String, Object> metadata;
    private final Map<String, Object> table;
    private final boolean succeeded;
    private final List<Hop> hops = new ArrayList<>();
    private LocalDateTime lastMeasuredEnd;

    static List<Hop> of(Event event, boolean servedByDataService, Map<String, Object> metadata, Map<String, Object> table) {
        EventPath path = new EventPath(event, metadata, table, EventLogService.isDataTable(event.getResponseMessage()));
        path.question();
        boolean domainDisabled = ChatResultCode.DOMAIN_DISABLED.getResult().equals(event.getResponseMessage());
        if (!domainDisabled && (servedByDataService || event.getRequestToLLMTimestamp() != null)) {
            path.throughAiLabAndDataService();
        } else {
            path.withoutDataService();
        }
        path.answer();
        return List.copyOf(path.hops);
    }

    static List<Participant> participants(List<Hop> path, String backend) {
        return Stream.of(new Participant(USER, "Business user", null), new Participant(BROWSER, "AIden GUI", "browser"),
                        new Participant(SERVER, "AIden GUI", "server"), new Participant(AI_PROXY, "AI Lab Proxy", null),
                        new Participant(LLM, "LLM", null),
                        new Participant(DATA_SERVICE, Objects.toString(backend, "Data service"), backend == null ? null : "data service"),
                        new Participant(DATABASE, Objects.toString(backend, "Database"), backend == null ? null : "database"),
                        new Participant(IDF, Objects.toString(backend, "IDF"), "data service"))
                .filter(participant -> path.stream().anyMatch(hop -> participant.key().equals(hop.from()) || participant.key().equals(hop.to())))
                .toList();
    }

    static List<Stage> stages(List<Hop> path, String backend) {
        boolean servedByIdf = path.stream().anyMatch(hop -> IDF.equals(hop.to()));
        Map<String, String> names = new LinkedHashMap<>();
        names.put(GUI_STAGE, "AIden GUI");
        names.put(AI_STAGE, "AI Lab");
        names.put(BACKEND_STAGE, Objects.toString(backend, servedByIdf ? "IDF" : "Data service"));
        return names.entrySet().stream().filter(name -> path.stream().anyMatch(hop -> name.getKey().equals(hop.stage())))
                .map(name -> stage(name.getKey(), name.getValue(), path.stream().filter(hop -> name.getKey().equals(hop.stage())).toList()))
                .toList();
    }

    static Map<String, Object> details(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            if (keysAndValues[i + 1] != null) {
                map.put((String) keysAndValues[i], keysAndValues[i + 1]);
            }
        }
        return map;
    }

    static Long millis(LocalDateTime from, LocalDateTime to) {
        return from == null || to == null ? null : MILLIS.between(from.truncatedTo(MILLIS), to.truncatedTo(MILLIS));
    }

    private static Stage stage(String key, String name, List<Hop> hops) {
        StepStatus status = Stream.of(FAILED, REJECTED).filter(stopped -> hops.stream().anyMatch(hop -> hop.status() == stopped))
                .findFirst().orElse(hops.stream().allMatch(hop -> hop.status() == SKIPPED) ? SKIPPED : SUCCESS);
        List<Long> measured = hops.stream().filter(hop -> !hop.reported()).map(Hop::durationMs).filter(Objects::nonNull).toList();
        Map<String, Object> details = new LinkedHashMap<>();
        hops.forEach(hop -> details.putAll(hop.details()));
        return new Stage(key, name, status,
                hops.stream().map(Hop::at).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null),
                measured.isEmpty() ? null : measured.stream().mapToLong(Long::longValue).sum(),
                hops.stream().map(Hop::error).filter(Objects::nonNull).findFirst().orElse(null), details);
    }

    private void question() {
        Map<String, Object> prompt = details("prompt", event.getRequestMessage());
        add(hop(GUI_STAGE, USER, BROWSER, "Asks the question").note(NOT_TIMED).details(prompt));
        add(hop(GUI_STAGE, BROWSER, SERVER, "Sends the question (POST /api/chat)").note(NOT_TIMED).details(prompt));
    }

    private void throughAiLabAndDataService() {
        LocalDateTime sentToAiLab = event.getRequestToLLMTimestamp();
        LocalDateTime answeredByAiLab = event.getResponseFromLLMTimestamp();
        LocalDateTime sentToDataService = event.getSqlExecutionTimestamp();
        LocalDateTime answeredByDataService = event.getSqlResponseTimestamp();
        String llmAnswer = event.getResponseFromLLM();
        boolean sqlGenerated = llmAnswer != null && llmAnswer.toLowerCase(Locale.ROOT).contains("select");
        String sql = sqlGenerated ? llmAnswer : null;
        Long serviceMillis = table.get(SERVICE_DURATION) instanceof Number reported ? reported.longValue() : null;
        Long roundTripMillis = millis(sentToDataService, answeredByDataService);

        StepStatus preparation = sentToAiLab != null || llmAnswer != null || succeeded ? SUCCESS : FAILED;
        StepStatus ai = preparation != SUCCESS ? SKIPPED : sqlGenerated ? SUCCESS : llmAnswer != null ? REJECTED : FAILED;
        StepStatus check = ai != SUCCESS ? SKIPPED : !succeeded && sentToAiLab != null && sentToDataService == null ? FAILED : SUCCESS;
        StepStatus data = check != SUCCESS ? SKIPPED : succeeded ? SUCCESS : FAILED;

        measured(hop(GUI_STAGE, SERVER, SERVER, "Registers the event and selects the prompt version").details(Map.of("metadata", metadata)),
                preparation, null, event.getRequestTimestamp(), sentToAiLab);

        int askedAiLab = add(hop(AI_STAGE, SERVER, AI_PROXY, "Sends the question and " + systemPrompt())
                .status(requestOf(ai)).at(sentToAiLab).details(details("prompt", event.getRequestMessage())));
        add(hop(AI_STAGE, AI_PROXY, LLM, "Forwards the request to the model").status(insideOf(ai)).note(INSIDE_AI_LAB));
        add(hop(AI_STAGE, LLM, AI_PROXY, "Generates the SQL").status(ai == FAILED ? UNKNOWN : ai).note(INSIDE_AI_LAB));
        measured(hop(AI_STAGE, AI_PROXY, SERVER, "Returns the SQL").details(details(sqlGenerated ? "sql" : "answer", llmAnswer)),
                ai, askedAiLab, sentToAiLab, answeredByAiLab);

        measured(hop(BACKEND_STAGE, SERVER, SERVER, "Stores the SQL and checks it before execution").details(details("sql", sql)),
                check, null, answeredByAiLab, sentToDataService);

        int askedDataService = add(hop(BACKEND_STAGE, SERVER, DATA_SERVICE, "Sends the SQL").status(requestOf(data)).at(sentToDataService)
                .details(details("sql", sql, "traceId", event.getRequestId())));
        int askedDatabase = add(hop(BACKEND_STAGE, DATA_SERVICE, DATABASE, "Runs the translated statement").status(insideOf(data))
                .note(serviceMillis == null ? INSIDE_DATA_SERVICE : null)
                .details(details("executedKdbSql", table.get("executedKdbSql"))));
        add(hop(BACKEND_STAGE, DATABASE, DATA_SERVICE, "Returns the rows").status(insideOf(data))
                .durationMs(serviceMillis).timedFromStep(serviceMillis == null ? null : askedDatabase).reported(serviceMillis != null)
                .note(serviceMillis == null ? INSIDE_DATA_SERVICE : REPORTED_BY_DATA_SERVICE));
        Map<String, Object> answer = new LinkedHashMap<>(table);
        if (serviceMillis != null && roundTripMillis != null && roundTripMillis >= serviceMillis) {
            answer.put(CONNECTION_DURATION, roundTripMillis - serviceMillis);
        }
        measured(hop(BACKEND_STAGE, DATA_SERVICE, SERVER, "Returns the data table").details(answer),
                data, askedDataService, sentToDataService, answeredByDataService);
    }

    private void withoutDataService() {
        LocalDateTime sentToIdf = event.getResponseFromLLMTimestamp();
        boolean servedByIdf = event.getFinalSparql() != null;
        StepStatus lookup = servedByIdf || succeeded ? SUCCESS
                : ChatResultCode.UNKNOWN.getResult().equals(event.getResponseMessage()) ? REJECTED : FAILED;

        boolean noBackendService = ChatResultCode.NO_BACKEND_SERVICE.getResult().equals(event.getResponseMessage());
        boolean domainDisabled = ChatResultCode.DOMAIN_DISABLED.getResult().equals(event.getResponseMessage());
        String lookupLabel = noBackendService ? "Registers the event and looks for a backend service of the domain"
                : domainDisabled ? "Registers the event and finds the domain disabled"
                : "Registers the event and looks up the prepared query";
        measured(hop(GUI_STAGE, SERVER, SERVER, lookupLabel).details(Map.of("metadata", metadata)),
                lookup, null, event.getRequestTimestamp(), servedByIdf ? sentToIdf : null);
        if (servedByIdf) {
            int askedIdf = add(hop(BACKEND_STAGE, SERVER, IDF, "Sends the SPARQL query").at(sentToIdf)
                    .details(details("sql", event.getFinalSparql())));
            measured(hop(BACKEND_STAGE, IDF, SERVER, "Returns the rows").details(table),
                    succeeded ? SUCCESS : FAILED, askedIdf, sentToIdf, event.getResponseTimestamp());
        }
    }

    private void answer() {
        LocalDateTime answered = event.getResponseTimestamp();
        StepStatus delivery = answered == null ? UNKNOWN : SUCCESS;
        Long storing = lastMeasuredEnd != null && answered != null && lastMeasuredEnd.isBefore(answered)
                ? millis(lastMeasuredEnd, answered) : null;
        add(hop(GUI_STAGE, SERVER, SERVER, "Stores the answer in the audit log").status(delivery)
                .at(storing == null ? answered : lastMeasuredEnd).durationMs(storing)
                .timedFromStep(storing == null ? null : hops.size() + 1)
                .note(storing == null && answered != null ? TIMED_WITH_PRECEDING_STEP : null));
        add(hop(GUI_STAGE, SERVER, BROWSER, "Returns the answer").status(delivery).note(NOT_TIMED));
        add(hop(GUI_STAGE, BROWSER, USER, succeeded ? "Shows the result table" : "Shows the message").status(delivery).note(NOT_TIMED)
                .details(succeeded ? Map.of() : details("answer", event.getResponseMessage())));
    }

    private String systemPrompt() {
        return event.getActiveConfigVersion() == null ? "the system prompt" : "system prompt version " + event.getActiveConfigVersion();
    }

    private Hop.HopBuilder hop(String stage, String from, String to, String label) {
        return Hop.builder().stage(stage).from(from).to(to).label(label).status(SUCCESS).details(Map.of());
    }

    private int add(Hop.HopBuilder hop) {
        Hop next = hop.step(hops.size() + 1).build();
        hops.add(next.status() == SKIPPED ? hop.at(null).note(null).details(Map.of()).build() : next);
        return hops.size();
    }

    private void measured(Hop.HopBuilder hop, StepStatus status, Integer requestStep, LocalDateTime start, LocalDateTime recordedEnd) {
        boolean stopped = status == FAILED || status == REJECTED;
        LocalDateTime end = recordedEnd == null && stopped ? event.getResponseTimestamp() : recordedEnd;
        Long duration = status == SKIPPED ? null : millis(start, end);
        if (duration != null) {
            lastMeasuredEnd = end;
        }
        add(hop.status(status).at(requestStep == null ? start : end).durationMs(duration)
                .timedFromStep(duration == null ? null : requestStep == null ? Integer.valueOf(hops.size() + 1) : requestStep)
                .error(stopped ? event.getResponseMessage() : null)
                .note(stopped && event.getResponseMessage() == null ? NO_ANSWER_RECORDED : null));
    }

    private static StepStatus requestOf(StepStatus exchange) {
        return exchange == SKIPPED ? SKIPPED : SUCCESS;
    }

    private static StepStatus insideOf(StepStatus exchange) {
        return exchange == FAILED ? UNKNOWN : exchange == REJECTED ? SUCCESS : exchange;
    }
}
