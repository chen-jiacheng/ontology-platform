-- De-identified finance mart used for phase-one acceptance and local demonstrations.
-- Production environments should map the ontology to approved warehouse views instead.

CREATE TABLE demo_payment_monthly (
    financial_period      CHAR(7)       NOT NULL,
    business_line_code    VARCHAR(64)   NOT NULL,
    product_code          VARCHAR(64)   NOT NULL,
    merchant_code         VARCHAR(64)   NOT NULL,
    channel_code          VARCHAR(64)   NOT NULL,
    reporting_currency    CHAR(3)       NOT NULL DEFAULT 'CNY',
    transaction_amount    DECIMAL(20,2) NOT NULL,
    transaction_count     BIGINT        NOT NULL,
    payment_income        DECIMAL(20,2) NOT NULL,
    channel_cost          DECIMAL(20,2) NOT NULL,
    budget_income         DECIMAL(20,2) NOT NULL,
    budget_channel_cost   DECIMAL(20,2) NOT NULL,
    data_as_of            DATETIME(3)   NOT NULL,
    PRIMARY KEY (financial_period, business_line_code, product_code, merchant_code, channel_code),
    KEY idx_demo_payment_dimensions (business_line_code, product_code, channel_code, financial_period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO demo_payment_monthly
  (financial_period, business_line_code, product_code, merchant_code, channel_code,
   reporting_currency, transaction_amount, transaction_count, payment_income,
   channel_cost, budget_income, budget_channel_cost, data_as_of)
SELECT DATE_FORMAT(DATE_ADD('2025-01-01', INTERVAL seq.n MONTH), '%Y-%m'),
       line.business_line_code,
       line.product_code,
       line.merchant_code,
       line.channel_code,
       'CNY',
       ROUND((80000000 + seq.n * 3200000) * line.factor, 2),
       ROUND((420000 + seq.n * 12000) * line.factor),
       ROUND((1800000 + seq.n * 65000) * line.factor, 2),
       ROUND((720000 + seq.n * 36000 + IF(seq.n >= 12, 90000, 0)) * line.factor, 2),
       ROUND((1850000 + seq.n * 68000) * line.factor, 2),
       ROUND((700000 + seq.n * 30000) * line.factor, 2),
       TIMESTAMP(DATE_ADD(LAST_DAY(DATE_ADD('2025-01-01', INTERVAL seq.n MONTH)), INTERVAL 1 DAY))
  FROM (
        SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
        UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
        UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
        UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
        UNION ALL SELECT 16 UNION ALL SELECT 17
       ) seq
 CROSS JOIN (
        SELECT 'DOMESTIC' business_line_code, 'ONLINE_PAY' product_code,
               'M_DEMO_001' merchant_code, 'CHANNEL_A' channel_code, 1.00 factor
        UNION ALL
        SELECT 'CROSS_BORDER', 'CROSS_BORDER_PAY', 'M_DEMO_002', 'CHANNEL_B', 0.62
       ) line;
