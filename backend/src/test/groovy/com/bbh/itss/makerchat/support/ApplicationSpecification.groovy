package com.bbh.itss.makerchat.support

import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.entity.user.UserRoleConfig
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.securityrequest.validatesession.UserProfile as SecurityProfile
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.EntityManager
import jakarta.servlet.http.Cookie
import org.springdoc.core.configuration.SpringDocConfiguration
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
import org.springframework.boot.test.autoconfigure.orm.jpa.AutoConfigureDataJpa
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import spock.lang.Specification

import java.nio.charset.StandardCharsets
import java.time.LocalDateTime

@SpringBootTest(classes = ApplicationSlice, properties = ['spring.jpa.show-sql=false', 'logging.level.com.bbh.itss.makerchat=WARN'])
@ContextConfiguration(initializers = ExternalServices.Starter)
@AutoConfigureDataJpa
@AutoConfigureTestDatabase
@AutoConfigureWebMvc
@ImportAutoConfiguration([MockMvcAutoConfiguration, SpringDocConfiguration, SpringDocConfigProperties, SpringDocWebMvcConfiguration])
@ActiveProfiles('test')
abstract class ApplicationSpecification extends Specification {

    static final long FOREIGN_EXCHANGE = 2L
    static final long FUND_ACCOUNTING = 3L
    static final String FOREIGN_EXCHANGE_ROLE = 'AIDEN_FX'
    static final String FIRST_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Answer with one SELECT statement.'
    static final String BUSINESS_USER = 'T100001'
    static final String PRODUCTION_MANAGER = 'T200002'
    static final String ADMINISTRATOR = 'T300003'
    static final String SESSION = 'session-of-the-browser'

    @Autowired
    MockMvc mvc
    @Autowired
    ObjectMapper objectMapper
    @Autowired
    EntityManager entityManager
    @Autowired
    ExternalServices services
    @Autowired
    SecurityContextAccessor securityContext

    SecurityProfile signedIn

    def setup() {
        securityContext.getUserProfile() >> { Optional.ofNullable(currentUser()) }
        signIn(BUSINESS_USER)
    }

    protected SecurityProfile currentUser() {
        signedIn
    }

    def cleanup() {
        services.reset()
    }

    protected void signIn(String lanId, String... productPermissions) {
        signedIn = Stub(SecurityProfile) {
            getWebId() >> lanId
            getName() >> lanId.toLowerCase()
            getProductPermissions() >> productPermissions
        }
    }

    protected void signInAsProductionManager() {
        signIn(PRODUCTION_MANAGER, 'gpm')
    }

    protected void signInAsAdministrator() {
        signIn(ADMINISTRATOR, 'admin')
    }

    protected void storeReferenceData() {
        leaveGeneratedDomainIdsAbove(FUND_ACCOUNTING)
        registerDomain(FOREIGN_EXCHANGE, 'Foreign Exchange', 1L)
        registerDomain(FUND_ACCOUNTING, 'Fund Accounting Central Pricing', null)
        def firstPrompt = entityManager.merge(new Config(domainId: FOREIGN_EXCHANGE, configVersion: 1L,
                systemPromptTemplate: FIRST_PROMPT, createdBy: 'SYSTEM'))
        entityManager.persist(new UserRoleConfig(userRoleFromAdminLite: FOREIGN_EXCHANGE_ROLE, configId: firstPrompt.listId,
                createdBy: 'SYSTEM'))
        entityManager.flush()
    }

    private void leaveGeneratedDomainIdsAbove(long highestFixedId) {
        def generated = 0L
        while (generated <= highestFixedId) {
            def placeholder = new DomainRegistry(domainDisplayName: 'Placeholder')
            entityManager.persist(placeholder)
            entityManager.flush()
            generated = placeholder.domainId
            entityManager.remove(placeholder)
            entityManager.flush()
        }
    }

    protected void registerDomain(long id, String name, Long activeVersion) {
        entityManager.createNativeQuery('insert into DIM_DOMAIN_REGISTRY (DOMAIN_ID, DOMAIN_DISPLAY_NAME,' +
                ' ACTIVE_CONFIG_VERSION, CREATED_TIMESTAMP, CREATED_BY) values (:id, :name, :version, :created, :by)')
                .setParameter('id', id).setParameter('name', name).setParameter('version', activeVersion)
                .setParameter('created', LocalDateTime.now()).setParameter('by', 'SYSTEM').executeUpdate()
    }

    protected UserProfile storeUser(String lanId, String permissions = 'read') {
        def user = entityManager.merge(new UserProfile(userLanId: lanId, userName: "User $lanId", permissionList: permissions,
                createdBy: 'SYSTEM'))
        entityManager.flush()
        user
    }

    protected MockHttpServletResponse send(MockHttpServletRequestBuilder request, Object body = null) {
        request.cookie(new Cookie('JSESSIONID', SESSION))
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body))
        }
        mvc.perform(request).andReturn().response
    }

    protected Object json(MockHttpServletResponse response) {
        objectMapper.readValue(response.getContentAsString(StandardCharsets.UTF_8), Object)
    }

    protected Object getJson(String path, Map<String, ?> query = [:]) {
        def request = MockMvcRequestBuilders.get(path)
        query.each { name, value -> request.queryParam(name, value as String) }
        answered(send(request))
    }

    protected Object postJson(String path, Object body) {
        answered(send(MockMvcRequestBuilders.post(path), body))
    }

    protected Object putJson(String path, Object body = null) {
        answered(send(MockMvcRequestBuilders.put(path), body))
    }

    protected MockHttpServletResponse delete(String path) {
        send(MockMvcRequestBuilders.delete(path))
    }

    protected Map openApplication() {
        getJson('/api/user/info') as Map
    }

    protected Map ask(String question, Long domainId = FOREIGN_EXCHANGE, Long groupId = null) {
        postJson('/api/chat', [question: question, groupId: groupId, domainId: domainId]) as Map
    }

    private Object answered(MockHttpServletResponse response) {
        assert response.status == 200: response.getContentAsString(StandardCharsets.UTF_8) ?: response.errorMessage
        response.contentLength == 0 && !response.contentAsString ? null : json(response)
    }
}
