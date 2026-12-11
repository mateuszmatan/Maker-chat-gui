package com.bbh.itss.makerchat.support

import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ApplicationListener
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.event.ContextClosedEvent

import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ExternalServices implements Closeable {

    static final String AI_LAB_PATH = '/ai-lab/workflows/run'
    static final String DATA_SERVICE_PATH = '/api/kdb/query'
    static final String AI_LAB_TOKEN = 'issued-for-tests'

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
                    "api.kdb-service.baseUrl=${services.baseUrl}",
                    "api.kdb-service.endpoint.querySql=${DATA_SERVICE_PATH}",
                    "api.idf-service.baseUrl=${services.baseUrl}",
                    'api.idf-service.endpoint.querySparql=/idf/sparql',
                    'api.fund-accounting.domainId=3').applyTo(context)
        }
    }

    final List<Call> aiLabCalls = new CopyOnWriteArrayList<>()
    final List<Call> dataServiceCalls = new CopyOnWriteArrayList<>()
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
        server.createContext(AI_LAB_PATH) { HttpExchange exchange -> answer(exchange, aiLabCalls, this.&aiLabAnswer) }
        server.createContext(DATA_SERVICE_PATH) { HttpExchange exchange -> answer(exchange, dataServiceCalls, this.&dataServiceAnswer) }
        server.start()
    }

    String getBaseUrl() {
        "http://${server.address.hostString}:${server.address.port}"
    }

    void reset() {
        aiLabCalls.clear()
        dataServiceCalls.clear()
        aiLabDelayMillis = 0
        dataServiceDelayMillis = 0
        everyTradeRows = 5_000
        aiLabAnswerReleased?.countDown()
        aiLabAnswerReleased = null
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

    private static void answer(HttpExchange exchange, List<Call> calls, Closure<List> answering) {
        try {
            def call = new Call(authorization: exchange.requestHeaders.getFirst('Authorization'),
                    contentType: exchange.requestHeaders.getFirst('Content-Type'),
                    requestId: exchange.requestHeaders.getFirst('X-Request-Id'),
                    body: exchange.requestBody.getText(StandardCharsets.UTF_8.name()))
            calls << call
            def (int status, String body) = answering(call)
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8)
            exchange.responseHeaders.add('Content-Type', status == 503 ? 'text/plain' : 'application/json')
            exchange.sendResponseHeaders(status, bytes.length)
            exchange.responseBody.write(bytes)
        } finally {
            exchange.close()
        }
    }
}
