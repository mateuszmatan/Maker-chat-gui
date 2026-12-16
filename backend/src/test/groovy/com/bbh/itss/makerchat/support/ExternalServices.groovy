package com.bbh.itss.makerchat.support

import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.repository.BackendServiceRepository
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ApplicationListener
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.event.ContextClosedEvent

import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ExternalServices implements Closeable {

    static final String AI_LAB_PATH = '/ai-lab/workflows/run'
    static final String DATA_SERVICE_PATH = '/api/kdb/query'
    static final String STANDBY_DATA_SERVICE_PATH = '/standby/api/kdb/query'
    static final String SPARQL_PATH = '/idf/sparql'
    static final String SENSITIVE_DATA_PATH = '/idf/sensitive-data'
    static final String HEALTH_PATH = '/actuator/health'
    static final String AI_LAB_TOKEN = 'issued-for-tests'
    static final String KDB_SERVICE = 'KDB service'
    static final String STANDBY_KDB_SERVICE = 'KDB service standby'
    static final String IDF_SERVICE = 'IDF service'
    static final long FOREIGN_EXCHANGE_DOMAIN = 2L
    static final long FUND_ACCOUNTING_DOMAIN = 3L

    static final String VOLUME_SQL = "SELECT currency_pair, SUM(notional_usd) AS volume_usd FROM fx_trades" +
            " WHERE trade_date >= '2026-01-01' GROUP BY currency_pair"
    static final String VOLUME_KDB_SQL = 'select volume_usd:sum notional_usd by currency_pair from fx_trades where trade_date>=2026.01.01'
    static final List<String> VOLUME_COLUMNS = ['currency_pair', 'volume_usd']
    static final List<Map<String, String>> VOLUME_ROWS = [[currency_pair: 'EUR/USD', volume_usd: '1284500000'],
                                                          [currency_pair: 'USD/JPY', volume_usd: '902300000']]
    static final String UNKNOWN_TABLE_SQL = "SELECT desk FROM settlement_desks WHERE trade_date >= '2026-01-01'"
    static final String UNKNOWN_TABLE_KDB_SQL = 'select desk from settlement_desks where trade_date>=2026.01.01'
    static final String UNKNOWN_TABLE_ERROR = 'settlement_desks'
    static final String UNRESOLVED_PLACEHOLDER_SQL = 'SELECT currency_pair FROM fx_trades WHERE trade_date >= START_DATE'
    static final String EVERY_TRADE_SQL = "SELECT trade_id, currency_pair, notional_usd FROM fx_trades WHERE trade_date >= '2026-01-01'"
    static final List<String> EVERY_TRADE_COLUMNS = ['trade_id', 'currency_pair', 'notional_usd']
    static final String AI_LAB_OUTAGE = 'The model deployment is switched off'
    static final String GATEWAY_ANSWER = 'no healthy upstream'
    static final String CLOSED_WITHOUT_ANSWER = 'Connection prematurely closed'
    static final List<String> SENSITIVE_SOURCES = ['confidential source one', 'confidential source two']
    static final List<Map<String, String>> FUND_PRICES = [[fund: 'Global Equity Fund', priceDate: '2026-12-10', price: '148.2201']]

    private static final ObjectMapper JSON = new ObjectMapper()

    static class Call {
        String authorization
        String contentType
        String requestId
        String body

        Map getJson() {
            JSON.readValue(body, Map)
        }
    }

    static class Starter implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        void initialize(ConfigurableApplicationContext context) {
            def services = new ExternalServices()
            context.beanFactory.registerSingleton('externalServices', services)
            context.addApplicationListener(new ApplicationListener<ContextClosedEvent>() {
                @Override
                void onApplicationEvent(ContextClosedEvent closed) {
                    services.close()
                }
            })
            TestPropertyValues.of(
                    "api.ai-lab.url=${services.baseUrl}${AI_LAB_PATH}",
                    "api.ai-lab.token=${AI_LAB_TOKEN}",
                    "api.idf-service.endpoint.querySensitiveData=${SENSITIVE_DATA_PATH}",
                    'api.status-check-reuse=0s',
                    'api.status-check-timeout=2s',
                    'api.fund-accounting.domainId=3').applyTo(context)
        }
    }

    static class SilentStarter extends Starter {
        @Override
        void initialize(ConfigurableApplicationContext context) {
            super.initialize(context)
            (context.beanFactory.getSingleton('externalServices') as ExternalServices).stopAnswering()
        }
    }

    final List<Call> aiLabCalls = new CopyOnWriteArrayList<>()
    final List<Call> dataServiceCalls = new CopyOnWriteArrayList<>()
    final List<Call> standbyDataServiceCalls = new CopyOnWriteArrayList<>()
    final List<Call> sparqlCalls = new CopyOnWriteArrayList<>()
    final List<Call> sensitiveDataCalls = new CopyOnWriteArrayList<>()
    final List<Call> healthCalls = new CopyOnWriteArrayList<>()
    final Set<String> silentPaths = new CopyOnWriteArraySet<>()
    volatile int healthStatus = 200
    volatile Integer gatewayStatusOfTheDataService
    volatile long aiLabDelayMillis
    volatile long dataServiceDelayMillis
    volatile int everyTradeRows = 5_000
    volatile CountDownLatch aiLabAnswerReleased

    private final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.loopbackAddress, 0), 0)

    ExternalServices() {
        server.executor = Executors.newCachedThreadPool { Runnable work ->
            def thread = new Thread(work, 'external-services')
            thread.daemon = true
            thread
        }
        serve(AI_LAB_PATH, 'POST', aiLabCalls, this.&aiLabAnswer)
        serve(DATA_SERVICE_PATH, 'POST', dataServiceCalls, this.&dataServiceAnswer)
        serve(STANDBY_DATA_SERVICE_PATH, 'POST', standbyDataServiceCalls, this.&dataServiceAnswer)
        serve(SPARQL_PATH, 'POST', sparqlCalls) { [200, JSON.writeValueAsString(FUND_PRICES)] }
        serve(SENSITIVE_DATA_PATH, 'GET', sensitiveDataCalls) { [200, JSON.writeValueAsString(SENSITIVE_SOURCES)] }
        serve(HEALTH_PATH, 'GET', healthCalls) { [healthStatus, JSON.writeValueAsString([status: healthStatus == 200 ? 'UP' : 'DOWN'])] }
        server.start()
    }

    String getBaseUrl() {
        "http://${server.address.hostString}:${server.address.port}"
    }

    String getHost() {
        server.address.hostString
    }

    int getPort() {
        server.address.port
    }

    void register(BackendServiceRepository repository) {
        repository.save(service(KDB_SERVICE, BackendServiceType.SQL, FOREIGN_EXCHANGE_DOMAIN, DATA_SERVICE_PATH))
        repository.save(service(IDF_SERVICE, BackendServiceType.IDF, FUND_ACCOUNTING_DOMAIN, SPARQL_PATH))
    }

    BackendService service(String name, BackendServiceType type, long domainId, String path) {
        new BackendService().setName(name).setType(type).setDomainId(domainId).setEndpointUrl("${baseUrl}${path}".toString())
                .setHealthUrl(HEALTH_PATH).setPort(port).setCreatedBy('SYSTEM').setCreatedTimestamp(LocalDateTime.now())
    }

    void reset() {
        [aiLabCalls, dataServiceCalls, standbyDataServiceCalls, sparqlCalls, sensitiveDataCalls, healthCalls]*.clear()
        silentPaths.clear()
        healthStatus = 200
        gatewayStatusOfTheDataService = null
        aiLabDelayMillis = 0
        dataServiceDelayMillis = 0
        everyTradeRows = 5_000
        aiLabAnswerReleased?.countDown()
        aiLabAnswerReleased = null
    }

    void stopAnswering(String... paths) {
        silentPaths.addAll(paths ?: [AI_LAB_PATH, DATA_SERVICE_PATH, STANDBY_DATA_SERVICE_PATH, SPARQL_PATH, SENSITIVE_DATA_PATH, HEALTH_PATH])
    }

    CountDownLatch holdAiLabAnswer() {
        aiLabAnswerReleased = new CountDownLatch(1)
    }

    @Override
    void close() {
        server.stop(0)
        (server.executor as ExecutorService).shutdownNow()
    }

    private List aiLabAnswer(Call call) {
        sleep(aiLabDelayMillis)
        aiLabAnswerReleased?.await(30, TimeUnit.SECONDS)
        def question = (call.json.params.prompt as String).toLowerCase(Locale.ROOT)
        if (question.contains('outage')) {
            return [503, AI_LAB_OUTAGE]
        }
        def answer = question.contains('delete') ? 'REJECT_AT_LLM_NO_DATA_MUTATION'
                : question.contains('weather') ? 'REJECT_AT_LLM_OUT_OF_SCOPE'
                : question.contains('desk') ? UNKNOWN_TABLE_SQL
                : question.contains('period') ? UNRESOLVED_PLACEHOLDER_SQL
                : question.contains('every trade') ? EVERY_TRADE_SQL
                : VOLUME_SQL
        [200, JSON.writeValueAsString([result: [sql: answer]])]
    }

    private List dataServiceAnswer(Call call) {
        long started = System.nanoTime()
        sleep(dataServiceDelayMillis)
        if (gatewayStatusOfTheDataService) {
            return [gatewayStatusOfTheDataService, GATEWAY_ANSWER]
        }
        def sql = call.body
        def answer = [executedSql: sql, traceId: call.requestId ?: UUID.randomUUID().toString()]
        if (sql.contains('settlement_desks')) {
            answer += [error: UNKNOWN_TABLE_ERROR, executedKdbSql: UNKNOWN_TABLE_KDB_SQL, rowCount: 0]
        } else if (sql == EVERY_TRADE_SQL) {
            answer += [columns: EVERY_TRADE_COLUMNS, executedKdbSql: 'select trade_id, currency_pair, notional_usd from fx_trades',
                       dataTable: (1..everyTradeRows).collect {
                           [trade_id: "T$it".toString(), currency_pair: it % 2 ? 'EUR/USD' : 'USD/JPY', notional_usd: (it * 1000).toString()]
                       }, rowCount: everyTradeRows]
        } else {
            answer += [columns: VOLUME_COLUMNS, dataTable: VOLUME_ROWS, executedKdbSql: VOLUME_KDB_SQL, rowCount: VOLUME_ROWS.size()]
        }
        answer.durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        [answer.error ? 500 : 200, JSON.writeValueAsString(answer)]
    }

    private void serve(String path, String method, List<Call> calls, Closure<List> answering) {
        server.createContext(path) { HttpExchange exchange ->
            try {
                if (path in silentPaths) {
                    return
                }
                if (exchange.requestMethod != method) {
                    exchange.sendResponseHeaders(405, -1)
                    return
                }
                def call = new Call(authorization: exchange.requestHeaders.getFirst('Authorization'),
                        contentType: exchange.requestHeaders.getFirst('Content-Type'),
                        requestId: exchange.requestHeaders.getFirst('X-Request-Id'),
                        body: exchange.requestBody.getText(StandardCharsets.UTF_8.name()))
                calls << call
                def (int status, String body) = answering(call)
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8)
                exchange.responseHeaders.add('Content-Type', body.startsWith('{') || body.startsWith('[') ? 'application/json' : 'text/plain')
                exchange.sendResponseHeaders(status, bytes.length)
                exchange.responseBody.write(bytes)
            } finally {
                exchange.close()
            }
        }
    }
}
