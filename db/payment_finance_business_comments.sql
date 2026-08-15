USE payment_finance_business_db;

ALTER TABLE dim_business_line COMMENT='业务线维度表',
  MODIFY business_line_code VARCHAR(32) COMMENT '业务线编码',
  MODIFY business_line_name VARCHAR(128) NOT NULL COMMENT '业务线名称',
  MODIFY owner_department VARCHAR(128) NOT NULL COMMENT '负责部门';

ALTER TABLE dim_product COMMENT='支付产品维度表',
  MODIFY product_code VARCHAR(32) COMMENT '产品编码',
  MODIFY product_name VARCHAR(128) NOT NULL COMMENT '产品名称',
  MODIFY business_line_code VARCHAR(32) NOT NULL COMMENT '所属业务线编码',
  MODIFY revenue_model VARCHAR(32) NOT NULL COMMENT '收入确认模式：代理人或主要责任人',
  MODIFY product_status VARCHAR(20) NOT NULL COMMENT '产品状态';

ALTER TABLE dim_channel COMMENT='支付渠道维度表',
  MODIFY channel_code VARCHAR(32) COMMENT '渠道编码',
  MODIFY channel_name VARCHAR(128) NOT NULL COMMENT '渠道名称',
  MODIFY channel_type VARCHAR(32) NOT NULL COMMENT '渠道类型';

ALTER TABLE dim_merchant COMMENT='案例商户维度表',
  MODIFY merchant_code VARCHAR(32) COMMENT '商户编码',
  MODIFY merchant_name VARCHAR(128) NOT NULL COMMENT '商户名称',
  MODIFY merchant_industry VARCHAR(64) NOT NULL COMMENT '商户行业',
  MODIFY merchant_tier VARCHAR(16) NOT NULL COMMENT '商户分层',
  MODIFY country_code CHAR(2) NOT NULL COMMENT '国家或地区代码';

ALTER TABLE fact_payment_finance_monthly COMMENT='支付公司月度财务经营事实表',
  MODIFY id BIGINT NOT NULL AUTO_INCREMENT COMMENT '事实记录主键',
  MODIFY financial_period CHAR(7) NOT NULL COMMENT '财务期间，格式 YYYY-MM',
  MODIFY business_line_code VARCHAR(32) NOT NULL COMMENT '业务线编码',
  MODIFY product_code VARCHAR(32) NOT NULL COMMENT '产品编码',
  MODIFY channel_code VARCHAR(32) NOT NULL COMMENT '支付渠道编码',
  MODIFY merchant_code VARCHAR(32) NOT NULL COMMENT '商户编码',
  MODIFY transaction_amount DECIMAL(20,2) NOT NULL COMMENT '交易金额',
  MODIFY transaction_count BIGINT NOT NULL COMMENT '交易笔数',
  MODIFY service_fee_revenue DECIMAL(18,2) NOT NULL COMMENT '服务费收入',
  MODIFY data_processing_revenue DECIMAL(18,2) NOT NULL COMMENT '数据处理收入',
  MODIFY cross_border_revenue DECIMAL(18,2) NOT NULL COMMENT '跨境交易收入',
  MODIFY value_added_revenue DECIMAL(18,2) NOT NULL COMMENT '增值服务收入',
  MODIFY client_incentive DECIMAL(18,2) NOT NULL COMMENT '客户激励及返佣',
  MODIFY channel_cost DECIMAL(18,2) NOT NULL COMMENT '通道成本',
  MODIFY network_cost DECIMAL(18,2) NOT NULL COMMENT '卡组织及网络成本',
  MODIFY fraud_loss DECIMAL(18,2) NOT NULL COMMENT '欺诈损失',
  MODIFY credit_loss DECIMAL(18,2) NOT NULL COMMENT '信用损失',
  MODIFY operations_expense DECIMAL(18,2) NOT NULL COMMENT '运营费用',
  MODIFY budget_net_revenue DECIMAL(18,2) NOT NULL COMMENT '预算净收入',
  MODIFY budget_total_cost DECIMAL(18,2) NOT NULL COMMENT '预算总成本',
  MODIFY data_as_of DATETIME NOT NULL COMMENT '数据截止时间';
