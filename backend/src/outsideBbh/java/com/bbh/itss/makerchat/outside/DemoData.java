package com.bbh.itss.makerchat.outside;

import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR_FROM_AI;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.ERROR_FROM_KDB;
import static com.bbh.itss.makerchat.dto.results.ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION;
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
    private static final String SYSTEM = "SYSTEM";

    private enum Outcome { SUCCESS, DATA_SERVICE_FAILURE, REJECTED_BY_LLM, AI_LAB_FAILURE }

    private record Scenario(String prompt, Outcome outcome) {}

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
        domain(FOREIGN_EXCHANGE, "Foreign Exchange", 2L);
        domain(FUND_ACCOUNTING, "Fund Accounting Central Pricing", 1L);
        prompt(FOREIGN_EXCHANGE, 1L, "You are an ANSI SQL generator for the FX volume dataset. Answer with a single SELECT statement.");
        Config activeFxPrompt = prompt(FOREIGN_EXCHANGE, 2L, "You are an ANSI SQL generator for the FX volume dataset. "
                + "Answer with a single SELECT statement, always filter by a date range and never modify data.");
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
        Scenario scenario = SCENARIOS.get(index % SCENARIOS.size());
        long domainId = index % FUND_ACCOUNTING_EVERY_NTH_EVENT == 0 ? FUND_ACCOUNTING : FOREIGN_EXCHANGE;
        long aiLabMillis = 700 + (index * 137L) % 2600;
        long dataServiceMillis = 90 + (index * 61L) % 900;
        LocalDateTime sentToLlm = requested.plusNanos(60_000_000);
        LocalDateTime llmAnswered = sentToLlm.plusNanos(aiLabMillis * 1_000_000);
        LocalDateTime sqlAnswered = llmAnswered.plusNanos(dataServiceMillis * 1_000_000);
        String requestId = UUID.randomUUID().toString();

        Event event = new Event().setSessionId("demo-session").setRequestId(requestId).setUserId(user.getUserId())
                .setRequestTimestamp(requested).setRequestMessage(scenario.prompt()).setRequestToLLMTimestamp(sentToLlm)
                .setActiveConfigVersion(domainId == FOREIGN_EXCHANGE ? 2L : 1L);
        switch (scenario.outcome()) {
            case SUCCESS -> event.setResponseFromLLM(VOLUME_SQL).setResponseFromLLMTimestamp(llmAnswered)
                    .setSqlExecuted(VOLUME_SQL).setSqlExecutionTimestamp(llmAnswered).setSqlResponseTimestamp(sqlAnswered)
                    .setResponseTimestamp(sqlAnswered.plusNanos(20_000_000)).setResponseMessage(objectMapper.writeValueAsString(
                            DemoServicesController.volumeResponse(VOLUME_SQL, requestId, dataServiceMillis)));
            case DATA_SERVICE_FAILURE -> event.setResponseFromLLM(UNKNOWN_COLUMN_SQL).setResponseFromLLMTimestamp(llmAnswered)
                    .setSqlExecutionTimestamp(llmAnswered).setResponseTimestamp(sqlAnswered)
                    .setResponseMessage(ERROR_FROM_KDB.getResult() + ": " + UNKNOWN_COLUMN_ERROR);
            case REJECTED_BY_LLM -> event.setResponseFromLLM(REJECT_AT_LLM_NO_DATA_MUTATION.name())
                    .setResponseFromLLMTimestamp(llmAnswered).setResponseTimestamp(llmAnswered)
                    .setResponseMessage(REJECT_AT_LLM_NO_DATA_MUTATION.getResult());
            case AI_LAB_FAILURE -> event.setResponseTimestamp(llmAnswered)
                    .setResponseMessage(ERROR_FROM_AI.getResult() + ": the AI service is temporarily unavailable (HTTP 503)");
        }

        ChatGroup group = new ChatGroup().setUserId(user.getUserId()).setDomainId(domainId)
                .setGroupName(scenario.prompt()).setCreatedTimestamp(requested);
        group.addEvent(event);
        chatGroups.save(group);
    }
}
