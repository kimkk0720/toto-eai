package com.toto.eai.config;

import com.toto.eai.export.FtpSettings;
import java.io.File;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class FtpConfig {
    /** 과제에서 받은 실제 FTP */
    @Bean
    @Profile("oracle")
    FtpSettings ftpSettings() {
        JsonNode conn = new ObjectMapper().readTree(new File("secrets/connections.json")).path("FTP_CONN");
        return new FtpSettings(conn.path("URL").asString().replaceFirst("^ftp://", ""),
                Integer.parseInt(conn.path("PORT").asString().strip()),
                conn.path("ID").asString(), conn.path("PASSWORD").asString(),
                conn.path("PATH").asString());
    }

    /** ./gradlew ftpServer 로 띄우는 로컬 서버 */
    @Bean
    @Profile("!oracle")
    FtpSettings localFtpSettings(@Value("${app.local-ftp.host}") String host,
                                 @Value("${app.local-ftp.port}") int port) {
        return new FtpSettings(host, port, "test", "test", "");
    }
}
