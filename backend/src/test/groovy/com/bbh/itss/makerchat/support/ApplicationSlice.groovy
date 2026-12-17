package com.bbh.itss.makerchat.support

import com.bbh.itss.makerchat.config.AccessConfig
import com.bbh.itss.makerchat.config.WebClientConfig
import com.bbh.itss.makerchat.config.WebConfig
import com.bbh.itss.makerchat.config.db.DbProperties
import com.bbh.itss.makerchat.config.db.DbSchemaDiagnostics
import com.bbh.itss.makerchat.controller.ChatController
import com.bbh.itss.makerchat.controller.ChatHistoryController
import com.bbh.itss.makerchat.controller.ExcelExportController
import com.bbh.itss.makerchat.controller.FeedbackController
import com.bbh.itss.makerchat.controller.UserController
import com.bbh.itss.makerchat.controller.admin.AdminController
import com.bbh.itss.makerchat.controller.admin.GpmController
import com.bbh.itss.makerchat.controller.advice.AdminApiExceptionHandler
import com.bbh.itss.makerchat.controller.advice.FeedbackExceptionHandler
import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry
import com.bbh.itss.makerchat.mapper.ChatGroupMapperImpl
import com.bbh.itss.makerchat.service.ChatAuditService
import com.bbh.itss.makerchat.service.ChatHistoryService
import com.bbh.itss.makerchat.service.ChatRequestService
import com.bbh.itss.makerchat.service.DlpSpringService
import com.bbh.itss.makerchat.service.DomainService
import com.bbh.itss.makerchat.service.ExportService
import com.bbh.itss.makerchat.service.FeedbackIssueReasonService
import com.bbh.itss.makerchat.service.ResponseFeedbackService
import com.bbh.itss.makerchat.service.SecurityService
import com.bbh.itss.makerchat.service.UserDomainContextService
import com.bbh.itss.makerchat.service.UserService
import com.bbh.itss.makerchat.repository.BackendServiceRepository
import com.bbh.itss.makerchat.service.admin.AccessService
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.admin.DomainAdminService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.admin.ServiceStatusService
import com.bbh.itss.makerchat.service.api.ai_lab.AIApiService
import com.bbh.itss.makerchat.service.api.ai_lab.AIDomainFileService
import com.bbh.itss.makerchat.service.api.ai_lab.AIService
import com.bbh.itss.makerchat.service.api.idf.IDFSensitiveDataService
import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService
import com.bbh.itss.makerchat.service.api.kdb.KDBSqlService
import com.bbh.itss.makerchat.service.cron.RefreshDLPSecureDataJob
import com.bbh.itss.makerchat.utils.PromptMock
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.ObjectFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.web.reactive.function.client.WebClient
import spock.mock.DetachedMockFactory

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties
@EnableJpaRepositories(basePackages = 'com.bbh.itss.makerchat.repository')
@EntityScan(basePackages = 'com.bbh.itss.makerchat.entity')
@Import([UserController, ChatController, ChatHistoryController, FeedbackController, ExcelExportController,
        AdminController, GpmController, AdminApiExceptionHandler, FeedbackExceptionHandler, AccessConfig, WebConfig, WebClientConfig,
        DbProperties, DbSchemaDiagnostics,
        UserService, DomainService, UserDomainContextService, ChatRequestService, ChatAuditService,
        ChatHistoryService, ChatGroupMapperImpl, ResponseFeedbackService, FeedbackIssueReasonService, ExportService,
        AIService, AIApiService, AIDomainFileService, KDBSqlService, IDFSparqlService, PromptMock,
        AccessService, PromptAdminService, EventLogService, ServiceStatusService, BackendServiceRegistry, DomainAdminService,
        DlpSpringService, IDFSensitiveDataService, RefreshDLPSecureDataJob])
class ApplicationSlice {

    private final DetachedMockFactory standIns = new DetachedMockFactory()

    @Bean
    SecurityContextAccessor securityContextAccessor() {
        standIns.Stub(SecurityContextAccessor)
    }

    @Bean
    SecurityService securityService(SecurityContextAccessor securityContextAccessor, ObjectFactory<HttpServletRequest> currentRequest) {
        new SecurityService(securityContextAccessor, currentRequest)
    }

    @Bean
    SplunkLogger splunkLogger() {
        standIns.Stub(SplunkLogger)
    }

    @Bean
    TokenizationDictionaryRegistry tokenizationDictionaryRegistry() {
        standIns.Stub(TokenizationDictionaryRegistry)
    }

    @Bean
    WebClient aiLabWebClient() {
        WebClient.create()
    }

    @Bean
    ApplicationRunner externalServicesRegistered(BackendServiceRepository repository, ExternalServices externalServices) {
        { ApplicationArguments arguments -> externalServices.register(repository) } as ApplicationRunner
    }
}
