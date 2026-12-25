package com.toto.eai.config;

import com.zaxxer.hikari.HikariDataSource;
import java.io.File;
import javax.sql.DataSource;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class OrderDbConfig {
    public record ApplicantKey(String value) {}

    private final JsonNode root = new ObjectMapper().readTree(new File("secrets/connections.json"));

    @Bean
    ApplicantKey applicantKey() {
        return new ApplicantKey(root.path("APPLICANT_KEY").asString());
    }

    @Bean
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
