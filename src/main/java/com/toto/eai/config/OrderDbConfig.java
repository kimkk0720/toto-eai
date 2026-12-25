package com.toto.eai.config;

import com.zaxxer.hikari.HikariDataSource;
import java.io.File;
import javax.sql.DataSource;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 과제에서 받은 실제 ORDER_TB. oracle 프로필에서만 연결한다 */
@Configuration
@Profile("oracle")
public class OrderDbConfig {
    private final JsonNode root = new ObjectMapper().readTree(new File("secrets/connections.json"));

    @Bean
    ApplicantKey applicantKey() {
        return new ApplicantKey(root.path("APPLICANT_KEY").asString());
    }

    @Bean
    @Primary
    DataSource orderDataSource() {
        JsonNode conn = root.path("ORDER_TB_CONN");
        String url = conn.path("URL").asString();
        if (!url.startsWith("jdbc:")) {
            url = "jdbc:oracle:thin:@" + url;
        }
        HikariDataSource ds = DataSourceBuilder.create().type(HikariDataSource.class)
                .url(url)
                .username(conn.path("ID").asString())
                .password(conn.path("PASSWORD").asString())
                .build();
        ds.setMaximumPoolSize(3);
        ds.setConnectionTimeout(10_000);
        return ds;
    }
}
