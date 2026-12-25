package com.toto.eai.tools;

import com.toto.eai.common.AesDecryptor;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 접속정보를 1회 수신해 secrets/ 폴더에 저장한다. 비밀값은 모두 환경변수로 받는다. */
public class BootstrapClient {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void main(String[] args) throws IOException, InterruptedException {
        String phone = env("APPLICANT_PHONE");
        String body = MAPPER.writeValueAsString(Map.of(
                "NAME", env("APPLICANT_NAME"),
                "PHONE_NUMBER", phone,
                "E_MAIL", env("APPLICANT_EMAIL")));
        String auth = Base64.getEncoder().encodeToString(
                (env("API_USERNAME") + ":" + env("API_PASSWORD")).getBytes(StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(URI.create(env("API_URL")))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Basic " + auth)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        }

        Path dir = Files.createDirectories(Path.of("secrets"));
        // 복호화가 실패해도 다시 확인할 수 있도록 원본부터 저장
        Files.writeString(dir.resolve("response.json"), response.body());

        JsonNode root = MAPPER.readTree(response.body());
        AesDecryptor decryptor = new AesDecryptor(phone);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("APPLICANT_KEY", root.path("APPLICANT_KEY").asString());
        for (String name : new String[] {"ORDER_TB_CONN", "SHIPMENT_TB_CONN", "FTP_CONN"}) {
            result.put(name, decryptNode(root.path(name), decryptor));
        }
        Files.writeString(dir.resolve("connections.json"),
                MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(result));

        byte[] sample = Base64.getMimeDecoder().decode(root.path("SAMPLE_DATA").asString());
        Files.writeString(dir.resolve("sample.xml"), new String(sample, Charset.forName("EUC-KR")));
        System.out.println("완료: secrets/ 폴더를 확인하세요");
    }

    /** CONN 필드가 암호문 하나인지, 필드별 암호문인지 문서상 불명확해 둘 다 처리 */
    private static Object decryptNode(JsonNode node, AesDecryptor decryptor) {
        if (node.isObject()) {
            Map<String, Object> map = new LinkedHashMap<>();
            node.properties().forEach(e -> map.put(e.getKey(), decryptNode(e.getValue(), decryptor)));
            return map;
        }
        return decryptor.decrypt(node.asString());
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("환경변수가 필요합니다: " + name);
        }
        return value;
    }
}
