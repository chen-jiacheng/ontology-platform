CREATE DATABASE payment_finance_business_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE payment_finance_business_db;

CREATE TABLE dim_business_line (
  business_line_code VARCHAR(32) PRIMARY KEY,
  business_line_name VARCHAR(128) NOT NULL,
  owner_department VARCHAR(128) NOT NULL
);
CREATE TABLE dim_product (
  product_code VARCHAR(32) PRIMARY KEY,
  product_name VARCHAR(128) NOT NULL,
  business_line_code VARCHAR(32) NOT NULL,
  revenue_model VARCHAR(32) NOT NULL,
  product_status VARCHAR(20) NOT NULL,
  FOREIGN KEY (business_line_code) REFERENCES dim_business_line(business_line_code)
);
CREATE TABLE dim_channel (
  channel_code VARCHAR(32) PRIMARY KEY,
  channel_name VARCHAR(128) NOT NULL,
  channel_type VARCHAR(32) NOT NULL
);
CREATE TABLE dim_merchant (
  merchant_code VARCHAR(32) PRIMARY KEY,
  merchant_name VARCHAR(128) NOT NULL,
  merchant_industry VARCHAR(64) NOT NULL,
  merchant_tier VARCHAR(16) NOT NULL,
  country_code CHAR(2) NOT NULL
);

INSERT INTO dim_business_line VALUES
('ACQUIRING','境内收单','收单事业部'),('CROSS_BORDER','跨境支付','跨境事业部'),
('DIGITAL_WALLET','数字钱包','钱包事业部'),('VALUE_ADDED','增值服务','企业服务部');
INSERT INTO dim_product VALUES
('ONLINE_ACQ','线上收单','ACQUIRING','AGENT','ACTIVE'),('QR_ACQ','聚合码支付','ACQUIRING','AGENT','ACTIVE'),
('CB_CARD','跨境卡收单','CROSS_BORDER','AGENT','ACTIVE'),('FX_SETTLE','跨境结售汇','CROSS_BORDER','PRINCIPAL','ACTIVE'),
('WALLET_PAY','钱包支付','DIGITAL_WALLET','AGENT','ACTIVE'),('WALLET_PROMO','钱包营销补贴','DIGITAL_WALLET','AGENT','REVIEW'),
('DATA_SERVICE','支付数据服务','VALUE_ADDED','PRINCIPAL','ACTIVE'),('ACCOUNT_SERVICE','账户与对账服务','VALUE_ADDED','PRINCIPAL','ACTIVE');
INSERT INTO dim_channel VALUES
('UNIONPAY','银联网络','CARD_NETWORK'),('VISA','Visa 网络','CARD_NETWORK'),
('MASTERCARD','Mastercard 网络','CARD_NETWORK'),('WALLET_NET','钱包内部网络','INTERNAL');
INSERT INTO dim_merchant VALUES
('M001','星海电商','电商','S','CN'),('M002','云途旅行','旅游','A','CN'),('M003','优选零售','零售','A','CN'),
('M004','极客数码','数码','B','CN'),('M005','四季餐饮','餐饮','B','CN'),('M006','环球票务','票务','A','SG'),
('M007','远航贸易','贸易','S','HK'),('M008','蓝鲸游戏','游戏','A','CN'),('M009','晨光教育','教育','B','CN'),
('M010','乐居生活','生活服务','B','CN'),('M011','北辰物流','物流','A','CN'),('M012','海外购','跨境电商','S','HK'),
('M013','橙子娱乐','娱乐','B','CN'),('M014','新城商超','零售','A','CN'),('M015','智联软件','软件','A','CN'),
('M016','东海航空','航空','S','CN'),('M017','健康在线','医疗','A','CN'),('M018','城市出行','出行','A','CN'),
('M019','绿洲酒店','酒店','B','CN'),('M020','创客平台','企业服务','A','CN');

CREATE TABLE fact_payment_finance_monthly (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  financial_period CHAR(7) NOT NULL,
  business_line_code VARCHAR(32) NOT NULL,
  product_code VARCHAR(32) NOT NULL,
  channel_code VARCHAR(32) NOT NULL,
  merchant_code VARCHAR(32) NOT NULL,
  transaction_amount DECIMAL(20,2) NOT NULL,
  transaction_count BIGINT NOT NULL,
  service_fee_revenue DECIMAL(18,2) NOT NULL,
  data_processing_revenue DECIMAL(18,2) NOT NULL,
  cross_border_revenue DECIMAL(18,2) NOT NULL,
  value_added_revenue DECIMAL(18,2) NOT NULL,
  client_incentive DECIMAL(18,2) NOT NULL,
  channel_cost DECIMAL(18,2) NOT NULL,
  network_cost DECIMAL(18,2) NOT NULL,
  fraud_loss DECIMAL(18,2) NOT NULL,
  credit_loss DECIMAL(18,2) NOT NULL,
  operations_expense DECIMAL(18,2) NOT NULL,
  budget_net_revenue DECIMAL(18,2) NOT NULL,
  budget_total_cost DECIMAL(18,2) NOT NULL,
  data_as_of DATETIME NOT NULL,
  UNIQUE KEY uk_finance_grain(financial_period,product_code,channel_code,merchant_code),
  KEY idx_finance_line_period(business_line_code,financial_period),
  KEY idx_finance_product_period(product_code,financial_period)
);

INSERT INTO fact_payment_finance_monthly
(financial_period,business_line_code,product_code,channel_code,merchant_code,transaction_amount,transaction_count,
 service_fee_revenue,data_processing_revenue,cross_border_revenue,value_added_revenue,client_incentive,
 channel_cost,network_cost,fraud_loss,credit_loss,operations_expense,budget_net_revenue,budget_total_cost,data_as_of)
WITH RECURSIVE periods AS (
  SELECT DATE('2024-01-01') month_start, 0 month_no
  UNION ALL SELECT DATE_ADD(month_start,INTERVAL 1 MONTH),month_no+1 FROM periods WHERE month_start<'2026-07-01'
), base AS (
  SELECT p.month_start,p.month_no,pr.product_code,pr.business_line_code,c.channel_code,m.merchant_code,
    CASE pr.product_code WHEN 'ONLINE_ACQ' THEN 90000000 WHEN 'QR_ACQ' THEN 52000000 WHEN 'CB_CARD' THEN 70000000
      WHEN 'FX_SETTLE' THEN 42000000 WHEN 'WALLET_PAY' THEN 36000000 WHEN 'WALLET_PROMO' THEN 18000000
      WHEN 'DATA_SERVICE' THEN 12000000 ELSE 9000000 END
    *(1+p.month_no*CASE WHEN pr.product_code='WALLET_PROMO' THEN 0.006 ELSE 0.018 END)
    *(CASE MONTH(p.month_start) WHEN 6 THEN 1.12 WHEN 11 THEN 1.28 WHEN 12 THEN 1.18 WHEN 2 THEN .82 ELSE 1 END)
    *(CASE c.channel_code WHEN 'UNIONPAY' THEN 1.15 WHEN 'WALLET_NET' THEN .72 ELSE .88 END)
    *(0.72+(CAST(SUBSTRING(m.merchant_code,2) AS UNSIGNED)%7)*0.08) AS volume
  FROM periods p JOIN dim_product pr
  JOIN dim_channel c ON (pr.business_line_code='CROSS_BORDER' AND c.channel_code IN ('VISA','MASTERCARD'))
    OR (pr.business_line_code='DIGITAL_WALLET' AND c.channel_code='WALLET_NET')
    OR (pr.business_line_code IN ('ACQUIRING','VALUE_ADDED') AND c.channel_code='UNIONPAY')
  JOIN dim_merchant m ON MOD(CAST(SUBSTRING(m.merchant_code,2) AS UNSIGNED),4)=MOD(ASCII(RIGHT(pr.product_code,1)),4)
), calc AS (
  SELECT *,
    volume*(CASE WHEN business_line_code='CROSS_BORDER' THEN .0105 WHEN business_line_code='VALUE_ADDED' THEN .0065 ELSE .0048 END) service_fee,
    volume*(CASE WHEN business_line_code='VALUE_ADDED' THEN .0035 ELSE .00055 END) processing_fee,
    volume*(CASE WHEN business_line_code='CROSS_BORDER' THEN .0068 ELSE 0 END) cross_border_fee,
    volume*(CASE WHEN business_line_code='VALUE_ADDED' THEN .0042 ELSE .00025 END) value_added_fee,
    volume*(CASE WHEN product_code='WALLET_PROMO' THEN .0095 WHEN business_line_code='ACQUIRING' THEN .00045 ELSE .00025 END) incentive,
    volume*(CASE WHEN channel_code IN ('VISA','MASTERCARD') THEN .0088 WHEN channel_code='UNIONPAY' THEN .0031 ELSE .0018 END) channel_fee,
    volume*(CASE WHEN channel_code IN ('VISA','MASTERCARD') THEN .0012 ELSE .00045 END) network_fee
  FROM base
)
SELECT DATE_FORMAT(month_start,'%Y-%m'),business_line_code,product_code,channel_code,merchant_code,
  ROUND(volume,2),ROUND(volume/180,0),ROUND(service_fee,2),ROUND(processing_fee,2),ROUND(cross_border_fee,2),ROUND(value_added_fee,2),ROUND(incentive,2),
  ROUND(channel_fee,2),ROUND(network_fee,2),ROUND(volume*(CASE WHEN product_code='WALLET_PROMO' THEN .0018 ELSE .00022 END),2),
  ROUND(volume*(CASE WHEN business_line_code='CROSS_BORDER' THEN .00032 ELSE .00012 END),2),
  ROUND(volume*(CASE WHEN product_code='WALLET_PROMO' THEN .0048 WHEN business_line_code='VALUE_ADDED' THEN .0012 ELSE .00075 END),2),
  ROUND((service_fee+processing_fee+cross_border_fee+value_added_fee-incentive)*1.075,2),
  ROUND((channel_fee+network_fee+volume*(CASE WHEN product_code='WALLET_PROMO' THEN .0018 ELSE .00022 END)+volume*(CASE WHEN business_line_code='CROSS_BORDER' THEN .00032 ELSE .00012 END)+volume*(CASE WHEN product_code='WALLET_PROMO' THEN .0048 WHEN business_line_code='VALUE_ADDED' THEN .0012 ELSE .00075 END))*.96,2),
  '2026-08-15 00:00:00'
FROM calc;

CREATE VIEW finance_monthly_performance AS
SELECT financial_period,business_line_code,product_code,channel_code,merchant_code,
  SUM(transaction_amount) transaction_amount,SUM(transaction_count) transaction_count,
  SUM(service_fee_revenue+data_processing_revenue+cross_border_revenue+value_added_revenue-client_incentive) payment_income,
  SUM(channel_cost+network_cost+fraud_loss+credit_loss+operations_expense) channel_cost,
  SUM(budget_net_revenue) budget_income,SUM(budget_total_cost) budget_channel_cost,
  SUM(service_fee_revenue) service_fee_revenue,SUM(data_processing_revenue) data_processing_revenue,
  SUM(cross_border_revenue) cross_border_revenue,SUM(value_added_revenue) value_added_revenue,
  SUM(client_incentive) client_incentive,SUM(network_cost) network_cost,SUM(fraud_loss) fraud_loss,
  SUM(credit_loss) credit_loss,SUM(operations_expense) operations_expense,MAX(data_as_of) data_as_of
FROM fact_payment_finance_monthly
GROUP BY financial_period,business_line_code,product_code,channel_code,merchant_code;
