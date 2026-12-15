package com.bbh.itss.makerchat.config.db

import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import jakarta.persistence.EntityManagerFactory
import jakarta.persistence.Table
import jakarta.persistence.metamodel.EntityType
import jakarta.persistence.metamodel.Metamodel
import org.hibernate.exception.SQLGrammarException
import spock.lang.Specification

import javax.sql.DataSource
import java.sql.Connection
import java.sql.DatabaseMetaData
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Statement

class DbSchemaDiagnosticsSpec extends Specification {

    static final String EVENT_PROBE = "SELECT 1 FROM FCT_EVENT_LOG WHERE 1 = 0"
    static final String CHAT_PROBE = "SELECT 1 FROM DIM_CHAT_GROUP WHERE 1 = 0"

    @Table(name = "MONTHLY REPORT")
    static class EntityWithTableNameThatNeedsQuoting {}

    static class EntityWithoutTableName {}

    def dataSource = Mock(DataSource)
    def connection = Mock(Connection)
    def statement = Mock(Statement)
    def ownerLookup = Mock(PreparedStatement)
    def metamodel = Mock(Metamodel)
    def entityManagerFactory = Mock(EntityManagerFactory)
    def diagnostics = new DbSchemaDiagnostics(dataSource, entityManagerFactory,
            new DbProperties(url: "jdbc:h2:mem:audit", username: "sa", defaultSchema: "AUDIT"))

    List<String> probes = []

    def setup() {
        entityManagerFactory.getMetamodel() >> metamodel
        connection.getMetaData() >> Mock(DatabaseMetaData)
        connection.createStatement() >> statement
        connection.prepareStatement(_ as String) >> ownerLookup
    }

    private EntityType entity(Class type) {
        Mock(EntityType) {
            getJavaType() >> type
            getName() >> type.simpleName
        }
    }

    private void mapped(Class... types) {
        metamodel.getEntities() >> (types.collect { entity(it) } as Set)
    }

    private void readable(Closure<Boolean> failsFor = { false }) {
        dataSource.getConnection() >> connection
        statement.executeQuery(_ as String) >> { String sql ->
            probes << sql
            if (failsFor(sql)) {
                throw new SQLException("ORA-00942: table or view does not exist", "42000", 942)
            }
            Mock(ResultSet)
        }
    }

    def "every entity table is probed with a query that reads no rows and the connection is returned"() {
        given:
        mapped(Event, ChatGroup)
        readable()

        when:
        diagnostics.runDiagnostics("application startup")

        then:
        1 * connection.close()
        0 * ownerLookup._
        probes.containsAll([EVENT_PROBE, CHAT_PROBE])
    }

    def "a table that cannot be read is searched for in other schemas and the remaining tables are still checked"() {
        given:
        mapped(Event, ChatGroup)
        readable { String sql -> sql == EVENT_PROBE }
        def owners = Mock(ResultSet) {
            next() >>> [true, false]
            getString(_) >> "OTHER_SCHEMA"
        }

        when:
        diagnostics.runDiagnostics("ORA-00942 in GET /api/user/info")

        then:
        1 * ownerLookup.setString(1, "FCT_EVENT_LOG")
        1 * ownerLookup.executeQuery() >> owners
        probes.contains(CHAT_PROBE)
    }

    def "a failing search in other schemas does not stop the check"() {
        given:
        mapped(Event, ChatGroup)
        readable { String sql -> sql == EVENT_PROBE }
        ownerLookup.executeQuery() >> { throw new SQLException("ALL_OBJECTS is not available") }

        when:
        diagnostics.runDiagnostics("application startup")

        then:
        noExceptionThrown()
        probes.contains(CHAT_PROBE)
    }

    def "a table name that needs quoting is skipped and an entity without a table name is probed by its entity name"() {
        given:
        mapped(EntityWithTableNameThatNeedsQuoting, EntityWithoutTableName)
        readable()

        when:
        diagnostics.runDiagnostics("application startup")

        then:
        probes.contains("SELECT 1 FROM EntityWithoutTableName WHERE 1 = 0")
        !probes.any { it.contains("MONTHLY REPORT") }
    }

    def "the Oracle session context is read from an external database and never from the embedded one"() {
        given:
        def diagnostics = new DbSchemaDiagnostics(dataSource, entityManagerFactory, new DbProperties(url: url, username: "audit"))
        mapped(Event)
        readable()

        when:
        diagnostics.runDiagnostics("application startup")

        then:
        probes.any { it.contains("SYS_CONTEXT") } == asked
        probes.contains(EVENT_PROBE)

        where:
        url                                       | asked
        "jdbc:oracle:thin:@//database:1521/AUDIT" | true
        "jdbc:h2:mem:aiden"                       | false
    }

    def "the start of the application is never stopped by the check"() {
        given:
        dataSource.getConnection() >> { throw new SQLException("connection pool is exhausted") }

        when:
        diagnostics.onStartup()

        then:
        noExceptionThrown()
        0 * metamodel._
    }

    def "a missing table is recognised by the Oracle code anywhere in the chain of causes"() {
        expect:
        DbSchemaDiagnostics.isTableMissing(failure) == missing

        where:
        failure                                                                                          | missing
        new IllegalStateException("ORA-00942: table or view does not exist")                             | true
        new RuntimeException("query failed", new SQLException("no such table", "42000", 942))            | true
        new RuntimeException("query failed", new SQLException("unique constraint violated", "23000", 1)) | false
        new RuntimeException()                                                                           | false
        null                                                                                             | false
    }

    def "a database failure is logged with every cause without failing itself"() {
        given:
        def missingTable = new SQLException("table or view does not exist", "42000", 942)

        when:
        DbSchemaDiagnostics.logDbFailure("UserService.save", new RuntimeException("could not execute statement",
                new SQLGrammarException("could not prepare statement", missingTable, "select u from USERS u")))
        DbSchemaDiagnostics.logDbFailure("UserService.save", null)

        then:
        noExceptionThrown()
    }
}
