package com.toto.eai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.toto.eai.export.FtpSettings;
import com.zaxxer.hikari.HikariDataSource;
import java.io.File;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 프로필별로 어느 DB와 FTP를 바라보는지만 확인한다.
 * 설정 클래스만 띄우므로 스케줄러와 API가 없고, 실제 DB와 FTP에는 접속하지 않는다.
 * 실패 메시지에 접속정보가 찍히지 않도록 값은 참/거짓으로만 비교한다.
 */
class ProfileConfigTest {
    private static final File CONNECTIONS = new File("secrets/connections.json");

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(OracleDbConfig.class, LocalDbConfig.class, FtpConfig.class);

    @Test
    void prodUsesRealOracleAndFtpWithoutConnecting() {
        assumeTrue(CONNECTIONS.exists(), "secrets/connections.json이 없어 건너뜀");
        JsonNode root = new ObjectMapper().readTree(CONNECTIONS);

        runner.withPropertyValues("spring.profiles.active=prod").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.containsBean("localDbConfig")).isFalse();
            assertOracle(context.getBean("orderDataSource", DataSource.class), root.path("ORDER_TB_CONN"));
            assertOracle(context.getBean("shipmentDataSource", DataSource.class), root.path("SHIPMENT_TB_CONN"));

            JsonNode conn = root.path("FTP_CONN");
            FtpSettings ftp = context.getBean(FtpSettings.class);
            assertThat(!ftp.host().isBlank() && conn.path("URL").asString().endsWith(ftp.host()))
                    .as("실제 FTP 서버").isTrue();
            assertThat(!ftp.user().isBlank() && ftp.user().equals(conn.path("ID").asString()))
                    .as("실제 FTP 계정").isTrue();

            assertThat(context.getEnvironment().getProperty("app.history.url"))
                    .startsWith("jdbc:h2:file:./data/history-prod;");
        });
    }

    @Test
    void localUsesH2AndLocalFtp() {
        runner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.containsBean("oracleDbConfig")).isFalse();
            for (String name : new String[] {"orderDataSource", "shipmentDataSource"}) {
                assertThat(context.getBean(name, DriverManagerDataSource.class).getUrl()).startsWith("jdbc:h2:");
            }
            assertThat(context.getBean(FtpSettings.class).host()).isEqualTo("localhost");
        });
    }

    private static void assertOracle(DataSource dataSource, JsonNode conn) {
        HikariDataSource ds = (HikariDataSource) dataSource;
        String url = conn.path("URL").asString();
        assertThat(!url.isBlank() && ds.getJdbcUrl().startsWith("jdbc:oracle:thin:") && ds.getJdbcUrl().endsWith(url))
                .as("실제 Oracle 주소").isTrue();
        assertThat(!conn.path("ID").asString().isBlank() && conn.path("ID").asString().equals(ds.getUsername()))
                .as("실제 Oracle 계정").isTrue();
        assertThat(ds.getHikariPoolMXBean()).as("접속 풀이 만들어지지 않음").isNull();
    }
}
