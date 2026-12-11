package com.bbh.itss.makerchat.config.db;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.JDBCException;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * TEMPORARY debugging helper for ORA-00942 (table or view does not exist).
 *
 * 1. Runs at startup and checks that EVERY table mapped by a JPA entity is reachable
 *    with the current connection (user + schema).
 * 2. Can be called on demand (see UserController) when ORA-00942 happens.
 * 3. Static logDbFailure(...) prints the failing SQL statement + Oracle error code of any exception,
 *    which is the only place where Hibernate tells which table is missing.
 *
 * Search the logs for the prefix [DB-DIAG].
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbSchemaDiagnostics {

    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9_$#]+");

    private final DataSource dataSource;
    private final EntityManagerFactory entityManagerFactory;
    private final DbProperties props;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        try {
            runDiagnostics("application startup");
        } catch (Exception e) {
            log.error("[DB-DIAG] diagnostics failed at startup", e);
        }
    }

    /** Checks every entity table and logs which ones are missing. Never throws. */
    public void runDiagnostics(String reason) {
        log.warn("[DB-DIAG] ===== schema diagnostics started (reason: {}) =====", reason);
        log.warn("[DB-DIAG] configured db.audit.url={}, username={}, defaultSchema={}",
                props.getUrl(), props.getUsername(), props.getDefaultSchema());

        try (Connection con = dataSource.getConnection()) {
            logConnectionInfo(con);

            List<String> missing = new ArrayList<>();
            for (EntityType<?> entity : entityManagerFactory.getMetamodel().getEntities()) {
                Table table = entity.getJavaType().getAnnotation(Table.class);
                String tableName = table != null && !table.name().isBlank()
                        ? table.name() : entity.getName();
                if (!checkTable(con, entity.getJavaType().getSimpleName(), tableName)) {
                    missing.add(tableName);
                }
            }

            if (missing.isEmpty()) {
                log.warn("[DB-DIAG] all entity tables are reachable with this connection. "
                        + "ORA-00942 then comes from something else: a native query, a different DB/schema at runtime, "
                        + "or missing SELECT grants for a specific operation (INSERT/UPDATE).");
            } else {
                log.error("[DB-DIAG] >>> MISSING / NOT ACCESSIBLE TABLES OR VIEWS: {}", missing);
            }
        } catch (Exception e) {
            log.error("[DB-DIAG] could not open a connection for diagnostics", e);
        }
        log.warn("[DB-DIAG] ===== schema diagnostics finished =====");
    }

    private void logConnectionInfo(Connection con) {
        try {
            DatabaseMetaData md = con.getMetaData();
            log.warn("[DB-DIAG] JDBC url={}, jdbcUser={}, product={} {}",
                    md.getURL(), md.getUserName(), md.getDatabaseProductName(), md.getDatabaseProductVersion());
        } catch (Exception e) {
            log.warn("[DB-DIAG] could not read connection metadata: {}", e.toString());
        }
        try {
            log.warn("[DB-DIAG] connection.getSchema()={}", con.getSchema());
        } catch (Exception e) {
            log.warn("[DB-DIAG] connection.getSchema() failed: {}", e.toString());
        }
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT SYS_CONTEXT('USERENV','CURRENT_SCHEMA'), SYS_CONTEXT('USERENV','SESSION_USER'), "
                             + "SYS_CONTEXT('USERENV','DB_NAME'), SYS_CONTEXT('USERENV','SERVICE_NAME') FROM DUAL")) {
            if (rs.next()) {
                log.warn("[DB-DIAG] Oracle CURRENT_SCHEMA={}, SESSION_USER={}, DB_NAME={}, SERVICE_NAME={}",
                        rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));
            }
        } catch (Exception e) {
            log.warn("[DB-DIAG] could not read Oracle session context: {}", e.toString());
        }
    }

    /** @return true when the table can be queried with the current connection */
    private boolean checkTable(Connection con, String entityName, String tableName) {
        if (!SAFE_NAME.matcher(tableName).matches()) {
            log.warn("[DB-DIAG] skipping table '{}' (entity {}): name needs quoting", tableName, entityName);
            return true;
        }
        try (Statement st = con.createStatement()) {
            st.setQueryTimeout(10);
            st.executeQuery("SELECT 1 FROM " + tableName + " WHERE 1 = 0").close();
            log.info("[DB-DIAG] OK       table={} (entity {})", tableName, entityName);
            return true;
        } catch (SQLException e) {
            log.error("[DB-DIAG] MISSING  table={} (entity {}) -> ORA-{} / SQLState={} : {}",
                    tableName, entityName, String.format("%05d", e.getErrorCode()), e.getSQLState(),
                    e.getMessage() == null ? "" : e.getMessage().replaceAll("\\s+", " ").trim());
            logWhereObjectExists(con, tableName);
            return false;
        }
    }

    /** Looks for an object with the same name in other schemas: hints at a wrong schema or a missing grant. */
    private void logWhereObjectExists(Connection con, String tableName) {
        String sql = "SELECT owner, object_type FROM all_objects WHERE object_name = ? "
                + "AND object_type IN ('TABLE','VIEW','SYNONYM')";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, tableName.toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                boolean found = false;
                while (rs.next()) {
                    found = true;
                    log.error("[DB-DIAG]          '{}' EXISTS as {} in schema {} -> wrong db.audit.defaultSchema / "
                                    + "current schema, or a synonym is missing",
                            tableName, rs.getString(2), rs.getString(1));
                }
                if (!found) {
                    log.error("[DB-DIAG]          '{}' is not visible to this DB user in ANY schema "
                            + "-> the table was not created in this database (run the DDL) or no grant was given", tableName);
                }
            }
        } catch (Exception e) {
            log.warn("[DB-DIAG]          could not search ALL_OBJECTS for {}: {}", tableName, e.toString());
        }
    }

    // ------------------------------------------------------------------------------------------
    // Exception helper
    // ------------------------------------------------------------------------------------------

    /**
     * Walks the cause chain and logs everything useful about a DB failure:
     * the SQL statement Hibernate was executing (contains the missing table name), the ORA code and SQLState.
     */
    public static void logDbFailure(String where, Throwable error) {
        log.error("[DB-DIAG] DB failure in {}: {}", where, error == null ? "null" : error.toString());
        Throwable t = error;
        int depth = 0;
        while (t != null && depth++ < 20) {
            if (t instanceof JDBCException jdbc) {
                log.error("[DB-DIAG]   hibernate {} | FAILING SQL: [{}] | errorCode={} | sqlState={}",
                        jdbc.getClass().getSimpleName(), jdbc.getSQL(), jdbc.getErrorCode(), jdbc.getSQLState());
            }
            if (t instanceof SQLException sql) {
                log.error("[DB-DIAG]   SQLException ORA-{} sqlState={} message={}",
                        String.format("%05d", sql.getErrorCode()), sql.getSQLState(), sql.getMessage());
            }
            if (t.getCause() == t) {
                break;
            }
            t = t.getCause();
        }
    }

    public static boolean isTableMissing(Throwable error) {
        Throwable t = error;
        int depth = 0;
        while (t != null && depth++ < 20) {
            if (t.getMessage() != null && t.getMessage().contains("ORA-00942")) {
                return true;
            }
            if (t instanceof SQLException sql && sql.getErrorCode() == 942) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
            t = t.getCause();
        }
        return false;
    }
}
