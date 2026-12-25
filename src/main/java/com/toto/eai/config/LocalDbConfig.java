package com.toto.eai.config;

import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 실제 DB에 테스트 데이터를 남기지 않기 위한 로컬 ORDER_TB와 SHIPMENT_TB. data/ 폴더를 지우면 이력과 함께 초기화된다 */
@Configuration
@Profile("!oracle")
public class LocalDbConfig {
    @Bean
    ApplicantKey applicantKey() {
        return new ApplicantKey("LOCAL-TEST");
    }

    @Bean
    @Primary
    DataSource orderDataSource(@Value("${app.local-order.url}") String url) {
        DataSource ds = new DriverManagerDataSource(url, "sa", "");
        new JdbcTemplate(ds).execute("""
                CREATE TABLE IF NOT EXISTS ORDER_TB (
                    ORDER_ID VARCHAR2(100) NOT NULL, APPLICANT_KEY VARCHAR2(100) NOT NULL,
                    USER_ID VARCHAR2(100), ITEM_ID VARCHAR2(100), NAME VARCHAR2(100),
                    ADDRESS VARCHAR2(100), ITEM_NAME VARCHAR2(100), PRICE VARCHAR2(100),
                    STATUS VARCHAR2(100), PRIMARY KEY (ORDER_ID, APPLICANT_KEY))""");
        return ds;
    }

    @Bean(defaultCandidate = false)
    DataSource shipmentDataSource(@Value("${app.local-shipment.url}") String url) {
        DataSource ds = new DriverManagerDataSource(url, "sa", "");
        new JdbcTemplate(ds).execute("""
                CREATE TABLE IF NOT EXISTS SHIPMENT_TB (
                    SHIPMENT_ID VARCHAR2(100) NOT NULL, APPLICANT_KEY VARCHAR2(100) NOT NULL,
                    ORDER_ID VARCHAR2(100), ITEM_ID VARCHAR2(100), ADDRESS VARCHAR2(100),
                    PRIMARY KEY (SHIPMENT_ID, APPLICANT_KEY))""");
        return ds;
    }
}
