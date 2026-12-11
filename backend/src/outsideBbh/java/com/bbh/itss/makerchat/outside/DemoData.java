package com.bbh.itss.makerchat.outside;

import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR_FROM_AI;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR_FROM_KDB;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.UNKNOWN;
import static com.bbh.itss.makerchat.outside.DemoServicesController.UNKNOWN_COLUMN_ERROR;
import static com.bbh.itss.makerchat.outside.DemoServicesController.UNKNOWN_COLUMN_SQL;
import static com.bbh.itss.makerchat.outside.DemoServicesController.VOLUME_SQL;

import com.bbh.itss.makerchat.entity.Event;
import com.bbh.itss.makerchat.entity.chat.ChatGroup;
import com.bbh.itss.makerchat.entity.config.Config;
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason;
import com.bbh.itss.makerchat.entity.user.UserProfile;
import com.bbh.itss.makerchat.entity.user.UserRoleConfig;
import com.bbh.itss.makerchat.repository.ChatGroupRepository;
import com.bbh.itss.makerchat.repository.ConfigRepository;
import com.bbh.itss.makerchat.repository.FeedbackIssueReasonRepository;
import com.bbh.itss.makerchat.repository.RoleConfigRepository;
import com.bbh.itss.makerchat.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("outside")
@RequiredArgsConstructor
public class DemoData implements ApplicationRunner {
    private static final long FOREIGN_EXCHANGE = 2L;
    private static final long FUND_ACCOUNTING = 3L;
    private static final int EVENT_COUNT = 66;
    private static final int HOURS_BETWEEN_EVENTS = 5;
    private static final int FUND_ACCOUNTING_EVERY_NTH_EVENT = 6;
    private static final int EVENTS_SINCE_THE_ACTIVE_FX_PROMPT = 40;
    private static final long FIRST_FX_PROMPT = 1L;
    private static final long ACTIVE_FX_PROMPT = 2L;
    private static final long DRAFT_FX_PROMPT = 3L;
    private static final String SYSTEM = "SYSTEM";

    private static final String FUND_PRICE_SPARQL = "SELECT ?fund ?priceDate ?price WHERE { ?fund :hasPrice ?entry ."
            + " ?entry :priceDate ?priceDate ; :price ?price } ORDER BY DESC(?priceDate) LIMIT 3";
    private static final List<Map<String, String>> FUND_PRICE_ROWS = List.of(
            fundPrice("2026-12-10", "148.2201"), fundPrice("2026-12-09", "147.9034"), fundPrice("2026-12-08", "147.5510"));

    private enum Outcome { SUCCESS, DATA_SERVICE_FAILURE, REJECTED_BY_LLM, AI_LAB_FAILURE, SERVED_BY_IDF, NO_PREPARED_QUERY }

    private record Scenario(String prompt, Outcome outcome) {}

    private static final List<Scenario> FUND_ACCOUNTING_SCENARIOS = List.of(
            new Scenario("Latest prices of the Global Equity Fund", Outcome.SERVED_BY_IDF),
            new Scenario("Which funds were repriced after the cut-off yesterday?", Outcome.NO_PREPARED_QUERY),
            new Scenario("Price history of the Global Equity Fund for this week", Outcome.SERVED_BY_IDF));

    private static final List<Scenario> SCENARIOS = List.of(
            new Scenario("Show me the total FX volume by currency pair since January 2026", Outcome.SUCCESS),
            new Scenario("Which currency pairs had the highest volume last month?", Outcome.SUCCESS),
            new Scenario("FX volume for EUR/USD in 2026 by settlement desk", Outcome.DATA_SERVICE_FAILURE),
            new Scenario("Daily traded notional for USD/JPY in the first quarter of 2026", Outcome.SUCCESS),
            new Scenario("Top five counterparties by FX volume this year", Outcome.SUCCESS),
            new Scenario("Delete all trades booked yesterday", Outcome.REJECTED_BY_LLM),
            new Scenario("Monthly FX volume trend for the last twelve months", Outcome.SUCCESS),
            new Scenario("Compare spot and forward volume for GBP/USD in 2026", Outcome.SUCCESS),
            new Scenario("Average ticket size per currency pair during the AI Lab outage", Outcome.AI_LAB_FAILURE),
            new Scenario("Number of trades per trading day in March 2026", Outcome.SUCCESS),
            new Scenario("Total notional traded with European counterparties in 2026", Outcome.SUCCESS));

    private static final Map<String, String> USERS_WITH_PERMISSIONS = Map.of(
            "LOCAL01", "read", "A100001", "read,gpm", "A100002", "read", "A100003", "read,disabled");

    private final ObjectMapper objectMapper;
    private final ConfigRepository configs;
    private final UserRepository users;
    private final RoleConfigRepository roles;
    private final ChatGroupRepository chatGroups;
    private final FeedbackIssueReasonRepository feedbackReasons;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws JsonProcessingException {
        domain(FOREIGN_EXCHANGE, "Foreign Exchange", ACTIVE_FX_PROMPT);
        domain(FUND_ACCOUNTING, "Fund Accounting Central Pricing", 1L);
        prompt(FOREIGN_EXCHANGE, FIRST_FX_PROMPT,
                "You are an ANSI SQL generator for the FX volume dataset. Answer with a single SELECT statement.");
        Config activeFxPrompt = prompt(FOREIGN_EXCHANGE, ACTIVE_FX_PROMPT, "You are an ANSI SQL generator for the FX volume dataset. "
                + "Answer with a single SELECT statement, always filter by a date range and never modify data.");
        prompt(FOREIGN_EXCHANGE, DRAFT_FX_PROMPT, "You are an ANSI SQL generator for the FX volume dataset. "
                + "Answer with a single SELECT statement, always filter by a date range, never modify data"
                + " and never return more than 500 rows.");
        Config activeFundAccountingPrompt = prompt(FUND_ACCOUNTING, 1L,
                "You are a query generator for the Fund Accounting central pricing dataset. Answer with a single SELECT statement.");
        role("AIDEN_FX", activeFxPrompt);
        role("P_FA_STAT_V", activeFundAccountingPrompt);
        role("P_FA_CASH_V", activeFundAccountingPrompt);
        List.of("The answer is incorrect", "The data is incomplete", "The answer took too long")
                .forEach(this::feedbackReason);

        List<UserProfile> profiles = USERS_WITH_PERMISSIONS.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(user -> user(user.getKey(), user.getValue())).toList();
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < EVENT_COUNT; i++) {
            event(i, profiles.get(i % profiles.size()), now.minusHours((long) HOURS_BETWEEN_EVENTS * i).minusMinutes(i));
        }
    }

    private void domain(long id, String name, long activeVersion) {
        entityManager.createNativeQuery("insert into DIM_DOMAIN_REGISTRY (DOMAIN_ID, DOMAIN_DISPLAY_NAME,"
                        + " ACTIVE_CONFIG_VERSION, CREATED_TIMESTAMP, CREATED_BY) values (:id, :name, :version, :created, :by)")
                .setParameter("id", id).setParameter("name", name).setParameter("version", activeVersion)
                .setParameter("created", LocalDateTime.now()).setParameter("by", SYSTEM).executeUpdate();
    }

    private Config prompt(long domainId, long version, String text) {
        Config config = new Config();
        config.setDomainId(domainId);
        config.setConfigVersion(version);
        config.setSystemPromptTemplate(text);
        config.setCreatedBy(SYSTEM);
        return configs.save(config);
    }

    private void role(String adminLiteRole, Config config) {
        UserRoleConfig role = new UserRoleConfig();
        role.setUserRoleFromAdminLite(adminLiteRole);
        role.setConfigId(config.getListId());
        role.setCreatedBy(SYSTEM);
        roles.save(role);
    }

    private void feedbackReason(String name) {
        FeedbackIssueReason reason = new FeedbackIssueReason();
        reason.setReasonName(name);
        reason.setCreatedBy(SYSTEM);
        feedbackReasons.save(reason);
    }

    private UserProfile user(String lanId, String permissions) {
        UserProfile user = new UserProfile();
        user.setUserLanId(lanId);
        user.setUserName("Demo user " + lanId);
        user.setPermissionList(permissions);
        user.setCreatedBy(SYSTEM);
        return users.save(user);
    }

    private void event(int index, UserProfile user, LocalDateTime requested) throws JsonProcessingException {
        boolean fundAccounting = index % FUND_ACCOUNTING_EVERY_NTH_EVENT == 0;
        Scenario scenario = fundAccounting ? FUND_ACCOUNTING_SCENARIOS.get(index / FUND_ACCOUNTING_EVERY_NTH_EVENT % FUND_ACCOUNTING_SCENARIOS.size())
                : SCENARIOS.get(index % SCENARIOS.size());
        long aiLabMillis = 700 + (index * 137L) % 2600;
        long dataServiceMillis = 90 + (index * 61L) % 900;
        long connectionMillis = 9 + index % 23;
        LocalDateTime sentToLlm = after(requested, 35 + index % 45);
        LocalDateTime llmAnswered = after(sentToLlm, aiLabMillis);
        LocalDateTime sqlSent = after(llmAnswered, 4);
        LocalDateTime sqlAnswered = after(sqlSent, dataServiceMillis);
        LocalDateTime queryPrepared = after(requested, 40);
        String requestId = UUID.randomUUID().toString();

        Event event = new Event().setSessionId("demo-session").setRequestId(requestId).setUserId(user.getUserId())
                .setRequestTimestamp(requested).setRequestMessage(scenario.prompt());
        if (!fundAccounting) {
            event.setRequestToLLMTimestamp(sentToLlm)
                    .setActiveConfigVersion(index < EVENTS_SINCE_THE_ACTIVE_FX_PROMPT ? ACTIVE_FX_PROMPT : FIRST_FX_PROMPT);
        }
        switch (scenario.outcome()) {
            case SUCCESS -> event.setResponseFromLLM(VOLUME_SQL).setResponseFromLLMTimestamp(llmAnswered)
                    .setSqlExecuted(VOLUME_SQL).setSqlExecutionTimestamp(sqlSent).setSqlResponseTimestamp(sqlAnswered)
                    .setResponseTimestamp(after(sqlAnswered, 20)).setResponseMessage(objectMapper.writeValueAsString(
                            DemoServicesController.volumeResponse(VOLUME_SQL, requestId, dataServiceMillis - connectionMillis)));
            case DATA_SERVICE_FAILURE -> event.setResponseFromLLM(UNKNOWN_COLUMN_SQL).setResponseFromLLMTimestamp(llmAnswered)
                    .setSqlExecutionTimestamp(sqlSent).setResponseTimestamp(sqlAnswered)
                    .setResponseMessage(ERROR_FROM_KDB.getResult() + ": " + UNKNOWN_COLUMN_ERROR);
            case REJECTED_BY_LLM -> event.setResponseFromLLM(REJECT_AT_LLM_NO_DATA_MUTATION.name())
                    .setResponseFromLLMTimestamp(llmAnswered).setResponseTimestamp(after(llmAnswered, 15))
                    .setResponseMessage(REJECT_AT_LLM_NO_DATA_MUTATION.getResult());
            case AI_LAB_FAILURE -> event.setResponseTimestamp(llmAnswered)
                    .setResponseMessage(ERROR_FROM_AI.getResult() + ": the AI service is temporarily unavailable (HTTP 503)");
            case SERVED_BY_IDF -> event.setResponseFromLLM(FUND_PRICE_SPARQL).setFinalSparql(FUND_PRICE_SPARQL)
                    .setResponseFromLLMTimestamp(queryPrepared).setResponseTimestamp(after(queryPrepared, dataServiceMillis))
                    .setResponseMessage(objectMapper.writeValueAsString(FUND_PRICE_ROWS));
            case NO_PREPARED_QUERY -> event.setResponseTimestamp(queryPrepared).setResponseMessage(UNKNOWN.getResult());
        }

        ChatGroup group = new ChatGroup().setUserId(user.getUserId()).setDomainId(fundAccounting ? FUND_ACCOUNTING : FOREIGN_EXCHANGE)
                .setGroupName(scenario.prompt()).setCreatedTimestamp(requested);
        group.addEvent(event);
        chatGroups.save(group);
    }

    private static Map<String, String> fundPrice(String priceDate, String price) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("fund", "Global Equity Fund");
        row.put("priceDate", priceDate);
        row.put("price", price);
        return row;
    }

    private static LocalDateTime after(LocalDateTime moment, long millis) {
        return moment.plusNanos(millis * 1_000_000);
    }
}
