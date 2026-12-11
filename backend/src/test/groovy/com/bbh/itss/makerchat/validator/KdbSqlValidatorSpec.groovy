package com.bbh.itss.makerchat.validator

import spock.lang.Specification
import spock.lang.Unroll

class KdbSqlValidatorSpec extends Specification {

    def "a read-only statement with resolved values is accepted"() {
        expect:
        KdbSqlValidator.validate(sql).isEmpty()

        where:
        sql << [
                "SELECT currency_pair, SUM(notional_usd) FROM fx_trades WHERE trade_date >= DATE '2026-01-01' GROUP BY currency_pair LIMIT 10",
                "  select created_by, updated_timestamp, deleted_flag from accounts",
                "SELECT MAX(a.closed_on) - MAX(t.trade_date) AS days_to_closure FROM accounts a",
        ]
    }

    @Unroll
    def "#description is not sent to the data service"() {
        expect:
        KdbSqlValidator.validate(sql) == Optional.of(reason)

        where:
        description                      | sql                                                | reason
        "a missing statement"            | null                                               | "The generated SQL is empty."
        "a blank statement"              | "   "                                              | "The generated SQL is empty."
        "an explanation instead of SQL"  | "Here is the query: SELECT 1"                      | "The generated SQL is not a SELECT statement."
        "a statement that modifies data" | "SELECT 1; DROP TABLE trades"                      | "The generated SQL contains a data-modifying keyword."
        "a hidden update"                | "select a from t; update t set a = 1"              | "The generated SQL contains a data-modifying keyword."
        "an unresolved placeholder"      | "SELECT a FROM t WHERE d >= DATE '{{start_date}}'" | "The generated SQL contains unresolved template placeholders."
        "an unresolved date keyword"     | "SELECT a FROM t WHERE y = CURRENT_YEAR"           | "The generated SQL contains unresolved template placeholders."
        "an unsupported date function"   | "SELECT DATEDIFF(day, a, b) FROM t"                | "The generated SQL uses date functions not supported by KDB."
        "a FETCH FIRST clause"           | "SELECT a FROM t FETCH FIRST 5 ROWS ONLY"          | "The generated SQL uses FETCH FIRST; LIMIT is required for KDB."
    }
}
