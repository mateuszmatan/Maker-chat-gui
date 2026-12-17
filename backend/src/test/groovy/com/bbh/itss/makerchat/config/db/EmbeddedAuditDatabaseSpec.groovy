package com.bbh.itss.makerchat.config.db

import com.bbh.itss.makerchat.dto.admin.AdminDtos.StepStatus
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.BackendServiceRepository
import com.bbh.itss.makerchat.repository.ChatGroupRepository
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.repository.EventRepository
import com.bbh.itss.makerchat.repository.FeedbackIssueReasonRepository
import com.bbh.itss.makerchat.repository.RoleConfigRepository
import com.bbh.itss.makerchat.repository.UserRepository
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.admin.DomainAdminService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.EventLogService.Filter
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.test.context.ContextConfiguration
import liquibase.integration.spring.SpringLiquibase
import spock.lang.Specification

import javax.sql.DataSource
import java.time.Duration
import java.time.LocalDateTime

@SpringBootTest(classes = [Context, DbProperties, DataSourceConfig, EmbeddedAuditDatabaseConfig, JpaConfig,
        EventLogService], properties = [
        'db.audit.url=jdbc:h2:mem:embedded-audit-database-spec;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE',
        'db.audit.driverClassName=org.h2.Driver', 'db.audit.username=sa', 'db.audit.timeZone=Pacific/Auckland',
        'db.audit.showSql=false', 'auth2.properties.userProfile.webId=T100001', 'spring.liquibase.enabled=false'])
@ContextConfiguration
class EmbeddedAuditDatabaseSpec extends Specification {

    static final String LOCAL_USER = 'T100001'
    static final long FOREIGN_EXCHANGE = 2L
    static final long FUND_ACCOUNTING = 3L
    static final long SECURITIES_LENDING = 4L
    static final Set<String> ROLES_OF_EVERY_USER = ['AIDEN_FX', 'P_FA_STAT_V', 'P_FA_CASH_V'] as Set

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties
    static class Context {
        @Bean
        ObjectMapper objectMapper() {
            new ObjectMapper()
        }

        @Bean
        BackendServiceRegistry backendServiceRegistry(BackendServiceRepository services, DomainRegistryRepository domains) {
            new BackendServiceRegistry(services, domains, null)
        }

        @Bean
        DomainAdminService domainAdminService(DomainRegistryRepository domains, ConfigRepository prompts, EventRepository events,
                                              BackendServiceRepository services) {
            new DomainAdminService(domains, prompts, events, services, null)
        }
    }

    @Autowired
    ApplicationContext context
    @Autowired
    DataSource dataSource
    @Autowired
    DomainRegistryRepository domains
    @Autowired
    ConfigRepository prompts
    @Autowired
    RoleConfigRepository roles
    @Autowired
    FeedbackIssueReasonRepository feedbackReasons
    @Autowired
    UserRepository users
    @Autowired
    ChatGroupRepository conversations
    @Autowired
    EventRepository events
    @Autowired
    EventLogService eventLog
    @Autowired
    BackendServiceRepository backendServices
    @Autowired
    BackendServiceRegistry registry
    @Autowired
    DomainAdminService domainAdmin

    def "an in-memory database is built without the password store and without the settings of the external database"() {
        expect:
        context.getBeanNamesForType(DataSourceConfig).length == 0
        context.getBeanNamesForType(DataSource).length == 1
        dataSource.connection.withCloseable { it.metaData.databaseProductName } == 'H2'
    }

    def "the schema comes from the Liquibase changelog of the embedded database even though Liquibase is switched off for other databases"() {
        expect:
        context.getBeanNamesForType(SpringLiquibase) as List == ['liquibase']
        context.getBean(SpringLiquibase).analyticsEnabled == false
    }

    def "the schema holds the domains, their prompt versions and the reference data"() {
        expect:
        domains.findAll().collectEntries { [it.domainId, it.domainDisplayName] } ==
                [(FOREIGN_EXCHANGE): 'Foreign Exchange', (FUND_ACCOUNTING): 'Fund Accounting Central Pricing',
                 (SECURITIES_LENDING): 'Securities Lending']
        domains.findAll().findAll { it.enabled }.every { it.activeConfigVersion == 1L }
        prompts.findByDomainIdOrderByConfigVersionDesc(FOREIGN_EXCHANGE)*.configVersion == [2L, 1L]
        prompts.findByDomainIdOrderByConfigVersionDesc(FUND_ACCOUNTING)*.configVersion == [1L]
        roles.findByUserRoleFromAdminLiteIn(ROLES_OF_EVERY_USER as List)*.userRoleFromAdminLite as Set == ROLES_OF_EVERY_USER
        feedbackReasons.count() == 3
        dataSource.connection.withCloseable { connection ->
            connection.createStatement().executeQuery('SELECT COUNT(*) FROM DATABASECHANGELOG').with { next(); getInt(1) }
        } == 15
    }

    def "the chat is offered the two enabled sample domains and the disabled one stays in the registry"() {
        expect:
        domains.findByDisabledTimestampIsNullOrderByDomainIdAsc()*.domainId == [FOREIGN_EXCHANGE, FUND_ACCOUNTING]
        !domains.findByDomainId(SECURITIES_LENDING).enabled
        domains.existsByDomainDisplayNameIgnoreCase('foreign exchange')
        !domains.existsByDomainDisplayNameIgnoreCaseAndDomainIdNot('FOREIGN EXCHANGE', FOREIGN_EXCHANGE)
    }

    def "the Admin panel lists every sample domain with its state, prompt versions, services and the time of the last prompt"() {
        given:
        def newestPrompt = events.findAll(Sort.by(Sort.Direction.DESC, 'requestTimestamp')).first().requestTimestamp

        when:
        def listed = domainAdmin.list()

        then:
        listed*.name() == ['Foreign Exchange', 'Fund Accounting Central Pricing', 'Securities Lending']
        listed*.enabled() == [true, true, false]
        listed*.activeVersion() == [1L, 1L, null]
        listed*.promptVersions() == [2L, 1L, 0L]
        listed*.prompts().sum() == 47
        listed*.prompts().last() == 0
        listed*.lastPrompt().take(2).max() == newestPrompt
        listed*.lastPrompt().take(2).every { Duration.between(it, newestPrompt).toDays() < 12 }
        listed*.lastPrompt().last() == null
        listed*.backend() == ['KDB service, KDB service standby', 'IDF service', null]
        listed*.deletable() == [false, false, true]
    }

    def "only a domain without prompt versions and without prompts from users is free to be deleted"() {
        expect:
        prompts.existsByDomainId(FOREIGN_EXCHANGE)
        events.existsByChatGroupDomainId(FUND_ACCOUNTING)
        !prompts.existsByDomainId(SECURITIES_LENDING)
        !events.existsByChatGroupDomainId(SECURITIES_LENDING)
    }

    def "the sample services are registered in the domains: two data services for foreign exchange and an IDF service for pricing"() {
        expect:
        registry.list().collect { [it.name(), it.type(), it.domainName(), it.endpoint(), it.health()] } == [
                ['KDB service', BackendServiceType.SQL, 'Foreign Exchange', 'http://localhost:8082/api/kdb/query', 'http://localhost:8082/actuator/health'],
                ['KDB service standby', BackendServiceType.SQL, 'Foreign Exchange', 'http://localhost:8083/api/kdb/query', 'http://localhost:8083/actuator/health'],
                ['IDF service', BackendServiceType.IDF, 'Fund Accounting Central Pricing', 'http://localhost:8089/api/query', 'http://localhost:8089/actuator/health']]
        registry.forDomain(FOREIGN_EXCHANGE, BackendServiceType.SQL)*.name == ['KDB service', 'KDB service standby']
        registry.forDomain(FUND_ACCOUNTING, BackendServiceType.IDF)*.name == ['IDF service']
    }

    def "the active prompt versions keep the prompt built into the application, so a real AI Lab gets the real prompt"() {
        expect:
        prompts.findByDomainIdAndConfigVersion(FOREIGN_EXCHANGE, 1L).get().systemPromptTemplate == null
        prompts.findByDomainIdAndConfigVersion(FOREIGN_EXCHANGE, 2L).get().systemPromptTemplate.startsWith('You generate ANSI SQL')
        !events.existsByChatGroupDomainIdAndActiveConfigVersion(FOREIGN_EXCHANGE, 2L)
        events.existsByChatGroupDomainIdAndActiveConfigVersion(FOREIGN_EXCHANGE, 1L)
    }

    def "the sample conversations belong to the user of the local profile and cover both domains"() {
        given:
        def localUser = users.findByUserLanId(LOCAL_USER).get()
        def history = conversations.findByUserId(localUser.userId, PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, 'updatedTimestamp')))

        expect:
        users.findByUserLanId(EmbeddedAuditDatabaseConfig.SAMPLE_USER).isEmpty()
        history.totalElements == 15
        history.content*.domainId as Set == [FOREIGN_EXCHANGE, FUND_ACCOUNTING] as Set
        history.content.first().groupName == 'Show me the total FX volume by currency pair since January 2026'
        history.content.every { it.updatedTimestamp >= it.createdTimestamp }
        users.count() == 4
        conversations.count() == 40
    }

    def "the times of the sample requests are relative to the start and are read back in the time zone of the application"() {
        given:
        def newest = events.findAll(Sort.by(Sort.Direction.DESC, 'requestTimestamp')).first()
        def oldest = events.findAll(Sort.by('requestTimestamp')).first()

        expect:
        Duration.between(newest.requestTimestamp, LocalDateTime.now()).abs().minusMinutes(9).abs() < Duration.ofMinutes(2)
        Duration.between(oldest.requestTimestamp, LocalDateTime.now()).toDays() == 12
        events.count() == 47
    }

    def "the GPM view reads every sample request: answered ones as data tables, the others with their message"() {
        when:
        def rows = eventLog.search(new Filter(null, null, null, null, false), 0, 200, 'requestTimestamp', true).content()
        def failures = rows.findAll { it.failed() }

        then:
        rows.size() == 47
        rows.findAll { !it.failed() }.every { it.failure() == null && it.durationMs() > 0 }
        failures*.failure().toSet() == [
                'KDB service is not responding (no answer within 120 seconds). KDB service standby is not responding (Connection refused).',
                'AI Lab is not responding (no answer in time).',
                'IDF service is not responding (HTTP 503).',
                'Error occurred during execution in KDB: kdb error: settlement_desk (unknown column)',
                'REJECT: I cannot modify data. Only query data is allowed.',
                'Sorry, I don’t have any information on that topic right now.'] as Set
        failures.size() == 16
    }

    def "the details of every sample request show a complete communication path"() {
        expect:
        events.findAll().every { event ->
            def details = eventLog.details(event.eventId)
            def stopped = details.stages().findAll { it.status() in [StepStatus.FAILED, StepStatus.REJECTED] }
            details.path().size() >= 6 && details.event().failed() == (stopped.size() == 1) &&
                    stopped.every { it.error() == event.responseMessage }
        }
    }

    def "a service that did not respond is reported at the stage of that service"() {
        expect:
        stoppedStageOf(message) == stage

        where:
        message                                                         | stage
        'AI Lab is not responding (no answer in time).'                 | 'AI Lab'
        'KDB service is not responding (no answer within 120 seconds). KDB service standby is not responding (Connection refused).' | 'KDB service standby'
        'IDF service is not responding (HTTP 503).'                     | 'IDF service'
    }

    def "new rows continue after the sample data and long statements fit into the audit table"() {
        given:
        def generatedSql = 'SELECT ' + ('volume_usd, ' * 800) + 'trades FROM fx_trades'

        when:
        def user = users.save(new UserProfile(userLanId: 'T900009', userName: 'New user', createdBy: 'SYSTEM'))
        def prompt = prompts.save(new Config(domainId: FOREIGN_EXCHANGE, configVersion: 3L, systemPromptTemplate: 'Next version'))
        def conversation = conversations.save(new ChatGroup(userId: user.userId, domainId: FOREIGN_EXCHANGE,
                groupName: 'New conversation', createdTimestamp: LocalDateTime.now()))
        def event = events.save(new Event(sessionId: 'session', requestId: 'request', requestTimestamp: LocalDateTime.now(),
                chatGroup: conversation, sqlExecuted: generatedSql))
        def service = backendServices.save(new BackendService(name: 'Oracle data service', type: BackendServiceType.SQL,
                domainId: FOREIGN_EXCHANGE, endpointUrl: 'http://localhost/api/oracle/query', healthUrl: '/actuator/health', port: 8084,
                createdBy: 'SYSTEM', createdTimestamp: LocalDateTime.now()))
        def domain = domains.save(new DomainRegistry(domainDisplayName: 'New domain', createdTimestamp: LocalDateTime.now()))

        then:
        domain.domainId == 5L
        domain.enabled
        user.userId == 5L
        prompt.listId == 4L
        conversation.groupId == 41L
        service.serviceId == 4L
        events.findByEventId(event.eventId).get().sqlExecuted.length() == generatedSql.length()

        cleanup:
        domains.delete(domain)
        backendServices.delete(service)
        events.delete(event)
        conversations.delete(conversation)
        prompts.delete(prompt)
        users.delete(user)
    }

    private String stoppedStageOf(String message) {
        def event = events.findAll().find { it.responseMessage == message }
        eventLog.details(event.eventId).stages().find { it.status() == StepStatus.FAILED }.name()
    }
}
