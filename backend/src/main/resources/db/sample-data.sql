SET @LOADED = LOCALTIMESTAMP;

INSERT INTO DIM_DOMAIN_REGISTRY (DOMAIN_ID, DOMAIN_DISPLAY_NAME, ACTIVE_CONFIG_VERSION, CREATED_TIMESTAMP, CREATED_BY) VALUES
    (2, 'Foreign Exchange', 1, DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    (3, 'Fund Accounting Central Pricing', 1, DATEADD(DAY, -60, @LOADED), 'SYSTEM');

INSERT INTO DIM_DOMAIN_REGISTRY (DOMAIN_ID, DOMAIN_DISPLAY_NAME, CREATED_TIMESTAMP, CREATED_BY, UPDATED_TIMESTAMP, UPDATED_BY,
                                 DISABLED_TIMESTAMP) VALUES
    (4, 'Securities Lending', DATEADD(DAY, -10, @LOADED), 'SYSTEM', DATEADD(DAY, -5, @LOADED), 'SYSTEM', DATEADD(DAY, -5, @LOADED));

INSERT INTO DIM_BACKEND_SERVICE (SERVICE_ID, SERVICE_NAME, SERVICE_TYPE, DOMAIN_ID, ENDPOINT_URL, HEALTH_URL, SERVICE_PORT,
                                 CREATED_TIMESTAMP, CREATED_BY) VALUES
    (1, 'KDB service', 'SQL', 2, 'http://localhost/api/kdb/query', '/actuator/health', 8082, DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    (2, 'KDB service standby', 'SQL', 2, 'http://localhost/api/kdb/query', '/actuator/health', 8083, DATEADD(DAY, -30, @LOADED), 'SYSTEM'),
    (3, 'IDF service', 'IDF', 3, 'http://localhost/api/query', '/actuator/health', 8089, DATEADD(DAY, -60, @LOADED), 'SYSTEM');

INSERT INTO DIM_CONFIGURATION_LIST (LIST_ID, DOMAIN_ID, CONFIG_VERSION, SYSTEM_PROMPT_TEMPLATE, CREATED_TIMESTAMP, CREATED_BY) VALUES
    (1, 2, 1, NULL, DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    (2, 2, 2, 'You generate ANSI SQL for the foreign exchange volume dataset. Answer with one SELECT statement, always filter by a date range and never return more than 500 rows.', DATEADD(DAY, -2, @LOADED), 'A100001'),
    (3, 3, 1, NULL, DATEADD(DAY, -60, @LOADED), 'SYSTEM');

INSERT INTO DIM_ROLE_PERMISSION_CONFIG_LOOKUP (USER_ROLE_FROM_ADMINLITE, CONFIG_ID, CREATED_TIMESTAMP, CREATED_BY) VALUES
    ('AIDEN_FX', 1, DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    ('P_FA_STAT_V', 3, DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    ('P_FA_CASH_V', 3, DATEADD(DAY, -60, @LOADED), 'SYSTEM');

INSERT INTO DIM_FEEDBACK_ISSUE_REASON (REASON_NAME, CREATED_TIMESTAMP, CREATED_BY) VALUES
    ('The answer is incorrect', DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    ('The data is incomplete', DATEADD(DAY, -60, @LOADED), 'SYSTEM'),
    ('The answer took too long', DATEADD(DAY, -60, @LOADED), 'SYSTEM');

INSERT INTO DIM_USER_PROFILE (USER_ID, USER_LAN_ID, USER_NAME, PERMISSION_LIST, CREATED_TIMESTAMP, CREATED_BY) VALUES
    (1, 'LOCAL01', 'Local user', 'read', DATEADD(DAY, -30, @LOADED), 'SYSTEM'),
    (2, 'A100001', 'Sample user A100001', 'read', DATEADD(DAY, -30, @LOADED), 'SYSTEM'),
    (3, 'A100002', 'Sample user A100002', 'read', DATEADD(DAY, -30, @LOADED), 'SYSTEM'),
    (4, 'A100003', 'Sample user A100003', 'read', DATEADD(DAY, -30, @LOADED), 'SYSTEM');

CREATE LOCAL TEMPORARY TABLE SAMPLE_RESULT (
    RESULT VARCHAR(40) PRIMARY KEY,
    GENERATED_QUERY VARCHAR(1000),
    QUERY_RUN_BY_THE_DATABASE VARCHAR(1000),
    COLUMN_NAMES VARCHAR(1000),
    ROW_VALUES VARCHAR(4000),
    ROW_COUNT INT
);

INSERT INTO SAMPLE_RESULT VALUES
    ('FX_VOLUME_BY_CURRENCY_PAIR',
     'SELECT currency_pair, SUM(notional_usd) AS volume_usd, COUNT(*) AS trades FROM fx_trades WHERE trade_date >= ''2026-01-01'' GROUP BY currency_pair ORDER BY volume_usd DESC',
     'select volume_usd:sum notional_usd, trades:count i by currency_pair from fx_trades where trade_date>=2026.01.01',
     '["currency_pair","volume_usd","trades"]',
     '[{"currency_pair":"EUR/USD","volume_usd":"1284500000","trades":"412"},{"currency_pair":"USD/JPY","volume_usd":"902300000","trades":"301"},{"currency_pair":"GBP/USD","volume_usd":"655100000","trades":"198"},{"currency_pair":"USD/CHF","volume_usd":"214900000","trades":"77"}]',
     4),
    ('FX_VOLUME_BY_MONTH',
     'SELECT trade_month, SUM(notional_usd) AS volume_usd FROM fx_trades WHERE trade_date >= ''2026-07-01'' GROUP BY trade_month ORDER BY trade_month',
     'select volume_usd:sum notional_usd by trade_month from fx_trades where trade_date>=2026.07.01',
     '["trade_month","volume_usd"]',
     '[{"trade_month":"2026-07","volume_usd":"498200000"},{"trade_month":"2026-08","volume_usd":"455900000"},{"trade_month":"2026-09","volume_usd":"512700000"},{"trade_month":"2026-10","volume_usd":"530100000"},{"trade_month":"2026-11","volume_usd":"476400000"}]',
     5),
    ('FX_UNKNOWN_COLUMN',
     'SELECT settlement_desk FROM fx_trades WHERE trade_date >= ''2026-01-01''',
     NULL, NULL, NULL, 0),
    ('FUND_PRICES',
     'SELECT ?fund ?priceDate ?price WHERE { ?fund :hasPrice ?entry . ?entry :priceDate ?priceDate ; :price ?price } ORDER BY DESC(?priceDate) LIMIT 3',
     NULL, NULL,
     '[{"fund":"Global Equity Fund","priceDate":"2026-12-10","price":"148.2201"},{"fund":"Global Equity Fund","priceDate":"2026-12-09","price":"147.9034"},{"fund":"Global Equity Fund","priceDate":"2026-12-08","price":"147.5510"}]',
     3);

CREATE LOCAL TEMPORARY TABLE SAMPLE_REQUEST (
    CONVERSATION INT,
    ASKED_MINUTES_AGO INT,
    USER_ID BIGINT,
    DOMAIN_ID BIGINT,
    OUTCOME VARCHAR(40),
    RESULT VARCHAR(40),
    AI_LAB_MILLIS INT,
    DATA_SERVICE_MILLIS INT,
    QUESTION VARCHAR(3000)
);

INSERT INTO SAMPLE_REQUEST VALUES
    (1, 18, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1420, 310, 'Show me the total FX volume by currency pair since January 2026'),
    (1, 14, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1180, 240, 'And how did the monthly volume develop since July 2026?'),
    (1, 9, 1, 2, 'DATA_SERVICE_NOT_RESPONDING', 'FX_VOLUME_BY_CURRENCY_PAIR', 1310, 120000, 'Repeat the first answer for EUR/USD only'),
    (2, 95, 1, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 620, 'Latest prices of the Global Equity Fund'),
    (2, 90, 1, 3, 'NO_PREPARED_QUERY', NULL, NULL, NULL, 'Which funds were repriced after the cut-off yesterday?'),
    (3, 260, 1, 2, 'REJECTED', NULL, 890, NULL, 'Delete all trades booked yesterday'),
    (4, 410, 1, 2, 'DATA_SERVICE_ERROR', 'FX_UNKNOWN_COLUMN', 1650, 180, 'FX volume for EUR/USD in 2026 by settlement desk'),
    (4, 404, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1270, 290, 'FX volume for EUR/USD in 2026 by currency pair'),
    (5, 1500, 1, 2, 'AI_LAB_NOT_RESPONDING', NULL, 30000, NULL, 'Average ticket size per currency pair in 2026'),
    (5, 1490, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 2210, 330, 'Average ticket size per currency pair in 2026'),
    (6, 1710, 1, 3, 'IDF_NOT_RESPONDING', 'FUND_PRICES', NULL, 5000, 'Price history of the Global Equity Fund for this week'),
    (6, 1700, 1, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 540, 'Price history of the Global Equity Fund for this week'),
    (7, 2950, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1540, 270, 'Monthly FX volume trend for the second half of 2026'),
    (8, 3120, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1390, 410, 'Which currency pairs had the highest volume this year?'),
    (9, 4400, 1, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 710, 'Latest prices of the Global Equity Fund'),
    (10, 5800, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1730, 350, 'Top currency pairs by number of trades in 2026'),
    (11, 7300, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1210, 230, 'Total notional traded per month since July 2026'),
    (12, 8700, 1, 2, 'REJECTED', NULL, 760, NULL, 'Update the notional of yesterday''s EUR/USD trades'),
    (13, 10200, 1, 3, 'NO_PREPARED_QUERY', NULL, NULL, NULL, 'Number of price corrections per fund in November 2026'),
    (14, 11600, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1480, 300, 'Compare the volume of EUR/USD and GBP/USD in 2026'),
    (15, 13100, 1, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1320, 260, 'FX volume per month for the last five months'),
    (16, 40, 2, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1190, 280, 'Total FX volume by currency pair in 2026'),
    (17, 130, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 2640, 520, 'Monthly traded notional since July 2026'),
    (18, 320, 4, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 580, 'Latest prices of the Global Equity Fund'),
    (19, 700, 2, 2, 'DATA_SERVICE_NOT_RESPONDING', 'FX_VOLUME_BY_CURRENCY_PAIR', 1250, 120000, 'Daily traded notional for USD/JPY in the first quarter of 2026'),
    (19, 695, 2, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1360, 340, 'Daily traded notional for USD/JPY in the first quarter of 2026'),
    (20, 1200, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 980, 250, 'Top five currency pairs by FX volume this year'),
    (21, 1650, 4, 2, 'AI_LAB_NOT_RESPONDING', NULL, 30000, NULL, 'Number of trades per trading day in March 2026'),
    (22, 2300, 2, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 660, 'Price history of the Global Equity Fund for this week'),
    (23, 2900, 3, 2, 'DATA_SERVICE_ERROR', 'FX_UNKNOWN_COLUMN', 1870, 150, 'FX volume by settlement desk in 2026'),
    (24, 3600, 4, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1440, 310, 'Monthly FX volume trend for the last five months'),
    (25, 4300, 2, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1560, 290, 'Compare spot volume for GBP/USD and USD/CHF in 2026'),
    (26, 5100, 3, 3, 'NO_PREPARED_QUERY', NULL, NULL, NULL, 'Which funds missed the pricing deadline last week?'),
    (27, 5900, 4, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1110, 270, 'Total notional traded per currency pair since January 2026'),
    (28, 6600, 2, 2, 'REJECTED', NULL, 820, NULL, 'Drop the table with the FX trades'),
    (29, 7400, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 3980, 880, 'Volume per month since July 2026 for all currency pairs'),
    (30, 8100, 4, 3, 'IDF_NOT_RESPONDING', 'FUND_PRICES', NULL, 5000, 'Latest prices of the Global Equity Fund'),
    (31, 8900, 2, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1290, 320, 'FX volume by currency pair for the current year'),
    (32, 9700, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1630, 360, 'Which currency pair had the most trades in 2026?'),
    (33, 10500, 4, 2, 'DATA_SERVICE_NOT_RESPONDING', 'FX_VOLUME_BY_MONTH', 1380, 120000, 'Monthly FX volume since July 2026'),
    (34, 11300, 2, 3, 'IDF_ANSWERED', 'FUND_PRICES', NULL, 730, 'Latest prices of the Global Equity Fund'),
    (35, 12100, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1170, 240, 'Total FX volume per month in the second half of 2026'),
    (36, 12900, 4, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1510, 300, 'FX volume by currency pair since January 2026'),
    (37, 14300, 2, 2, 'AI_LAB_NOT_RESPONDING', NULL, 30000, NULL, 'Largest trades of the last quarter'),
    (38, 15800, 3, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1340, 280, 'Traded volume by currency pair in 2026'),
    (39, 17200, 4, 2, 'ANSWERED', 'FX_VOLUME_BY_MONTH', 1460, 330, 'Development of the monthly FX volume since July 2026'),
    (40, 18700, 2, 2, 'ANSWERED', 'FX_VOLUME_BY_CURRENCY_PAIR', 1220, 260, 'Show the FX volume and the number of trades by currency pair');

INSERT INTO DIM_CHAT_GROUP (GROUP_ID, USER_ID, DOMAIN_ID, GROUP_NAME, CREATED_TIMESTAMP, UPDATED_TIMESTAMP)
SELECT FIRST_REQUEST.CONVERSATION, FIRST_REQUEST.USER_ID, FIRST_REQUEST.DOMAIN_ID, FIRST_REQUEST.QUESTION,
       DATEADD(MINUTE, -FIRST_REQUEST.ASKED_MINUTES_AGO, @LOADED),
       DATEADD(MINUTE, -(SELECT MIN(LATER.ASKED_MINUTES_AGO) FROM SAMPLE_REQUEST LATER
                         WHERE LATER.CONVERSATION = FIRST_REQUEST.CONVERSATION), @LOADED)
FROM SAMPLE_REQUEST FIRST_REQUEST
WHERE FIRST_REQUEST.ASKED_MINUTES_AGO = (SELECT MAX(EARLIER.ASKED_MINUTES_AGO) FROM SAMPLE_REQUEST EARLIER
                                         WHERE EARLIER.CONVERSATION = FIRST_REQUEST.CONVERSATION);

CREATE LOCAL TEMPORARY TABLE SAMPLE_EVENT AS
SELECT REQUEST.*, RESULT.GENERATED_QUERY, RESULT.QUERY_RUN_BY_THE_DATABASE, RESULT.COLUMN_NAMES, RESULT.ROW_VALUES, RESULT.ROW_COUNT,
       REPLACE(CAST(RANDOM_UUID() AS VARCHAR), '-', '') AS REQUEST_ID,
       DATEADD(MINUTE, -REQUEST.ASKED_MINUTES_AGO, @LOADED) AS ASKED,
       DATEADD(MILLISECOND, 40, DATEADD(MINUTE, -REQUEST.ASKED_MINUTES_AGO, @LOADED)) AS PREPARED,
       DATEADD(MILLISECOND, 40 + COALESCE(REQUEST.AI_LAB_MILLIS, 0), DATEADD(MINUTE, -REQUEST.ASKED_MINUTES_AGO, @LOADED)) AS AI_LAB_DONE,
       DATEADD(MILLISECOND, 44 + COALESCE(REQUEST.AI_LAB_MILLIS, 0), DATEADD(MINUTE, -REQUEST.ASKED_MINUTES_AGO, @LOADED)) AS QUERY_SENT,
       DATEADD(MILLISECOND, 44 + COALESCE(REQUEST.AI_LAB_MILLIS, 0) + COALESCE(REQUEST.DATA_SERVICE_MILLIS, 0),
               DATEADD(MINUTE, -REQUEST.ASKED_MINUTES_AGO, @LOADED)) AS QUERY_DONE
FROM SAMPLE_REQUEST REQUEST LEFT JOIN SAMPLE_RESULT RESULT ON RESULT.RESULT = REQUEST.RESULT;

INSERT INTO FCT_EVENT_LOG (SESSION_ID, REQUEST_ID, REQUEST_TIMESTAMP, USER_ID, GROUP_ID, REQUEST_MESSAGE, ACTIVE_CONFIG_VERSION,
                           REQUEST_TO_LLM_TIMESTAMP, RESPONSE_FROM_LLM, RESPONSE_FROM_LLM_TIMESTAMP, FINAL_REQUEST_B4_LLM,
                           SQL_EXECUTED, SQL_EXECUTION_TIMESTAMP, SQL_RESPONSE_TIMESTAMP, RESPONSE_TIMESTAMP, RESPONSE_MESSAGE,
                           BACKEND_SERVICE_NAME)
SELECT 'sample-session', REQUEST_ID, ASKED, USER_ID, CONVERSATION, QUESTION,
       CASE WHEN DOMAIN_ID = 2 THEN 1 END,
       CASE WHEN DOMAIN_ID = 2 THEN PREPARED END,
       CASE WHEN OUTCOME = 'REJECTED' THEN 'REJECT_AT_LLM_NO_DATA_MUTATION'
            WHEN OUTCOME <> 'AI_LAB_NOT_RESPONDING' THEN GENERATED_QUERY END,
       CASE WHEN OUTCOME IN ('IDF_ANSWERED', 'IDF_NOT_RESPONDING') THEN PREPARED
            WHEN OUTCOME IN ('ANSWERED', 'DATA_SERVICE_ERROR', 'DATA_SERVICE_NOT_RESPONDING', 'REJECTED') THEN AI_LAB_DONE END,
       CASE WHEN OUTCOME IN ('IDF_ANSWERED', 'IDF_NOT_RESPONDING') THEN GENERATED_QUERY END,
       CASE WHEN OUTCOME = 'ANSWERED' THEN GENERATED_QUERY END,
       CASE WHEN OUTCOME IN ('ANSWERED', 'DATA_SERVICE_ERROR', 'DATA_SERVICE_NOT_RESPONDING') THEN QUERY_SENT END,
       CASE WHEN OUTCOME = 'ANSWERED' THEN QUERY_DONE END,
       CASE OUTCOME WHEN 'ANSWERED' THEN DATEADD(MILLISECOND, 20, QUERY_DONE)
                    WHEN 'REJECTED' THEN DATEADD(MILLISECOND, 15, AI_LAB_DONE)
                    WHEN 'AI_LAB_NOT_RESPONDING' THEN AI_LAB_DONE
                    WHEN 'NO_PREPARED_QUERY' THEN PREPARED
                    ELSE QUERY_DONE END,
       CASE OUTCOME
            WHEN 'ANSWERED' THEN '{"dataTable":' || ROW_VALUES || ',"columns":' || COLUMN_NAMES
                || ',"executedKdbSql":"' || QUERY_RUN_BY_THE_DATABASE || '","executedSql":"' || GENERATED_QUERY
                || '","error":null,"durationMs":' || (DATA_SERVICE_MILLIS - 12) || ',"rowCount":' || ROW_COUNT
                || ',"traceId":"' || REQUEST_ID || '"}'
            WHEN 'IDF_ANSWERED' THEN ROW_VALUES
            WHEN 'DATA_SERVICE_ERROR' THEN 'Error occurred during execution in KDB: kdb error: settlement_desk (unknown column)'
            WHEN 'DATA_SERVICE_NOT_RESPONDING' THEN 'KDB service is not responding (no answer within 120 seconds). '
                || 'KDB service standby is not responding (Connection refused).'
            WHEN 'AI_LAB_NOT_RESPONDING' THEN 'AI Lab is not responding (no answer in time).'
            WHEN 'IDF_NOT_RESPONDING' THEN 'IDF service is not responding (HTTP 503).'
            WHEN 'REJECTED' THEN 'REJECT: I cannot modify data. Only query data is allowed.'
            WHEN 'NO_PREPARED_QUERY' THEN 'Sorry, I don’t have any information on that topic right now.' END,
       CASE WHEN OUTCOME IN ('ANSWERED', 'DATA_SERVICE_ERROR') THEN 'KDB service'
            WHEN OUTCOME = 'DATA_SERVICE_NOT_RESPONDING' THEN 'KDB service standby'
            WHEN OUTCOME IN ('IDF_ANSWERED', 'IDF_NOT_RESPONDING') THEN 'IDF service' END
FROM SAMPLE_EVENT
ORDER BY ASKED;

DROP TABLE SAMPLE_EVENT;
DROP TABLE SAMPLE_REQUEST;
DROP TABLE SAMPLE_RESULT;

ALTER TABLE DIM_DOMAIN_REGISTRY ALTER COLUMN DOMAIN_ID RESTART WITH (SELECT MAX(DOMAIN_ID) + 1 FROM DIM_DOMAIN_REGISTRY);
ALTER TABLE DIM_CONFIGURATION_LIST ALTER COLUMN LIST_ID RESTART WITH (SELECT MAX(LIST_ID) + 1 FROM DIM_CONFIGURATION_LIST);
ALTER TABLE DIM_USER_PROFILE ALTER COLUMN USER_ID RESTART WITH (SELECT MAX(USER_ID) + 1 FROM DIM_USER_PROFILE);
ALTER TABLE DIM_CHAT_GROUP ALTER COLUMN GROUP_ID RESTART WITH (SELECT MAX(GROUP_ID) + 1 FROM DIM_CHAT_GROUP);
ALTER TABLE DIM_BACKEND_SERVICE ALTER COLUMN SERVICE_ID RESTART WITH (SELECT MAX(SERVICE_ID) + 1 FROM DIM_BACKEND_SERVICE);
