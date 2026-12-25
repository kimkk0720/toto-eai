package com.toto.eai.config;

import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

@Configuration
public class OrderTxConfig {
    /** 커밋 오류를 INSERT 오류와 구분하려고(TransactionSystemException) 직접 등록한다 */
    @Bean
    @Primary
    DataSourceTransactionManager orderTransactionManager(DataSource orderDataSource) {
        return new DataSourceTransactionManager(orderDataSource);
    }
}
