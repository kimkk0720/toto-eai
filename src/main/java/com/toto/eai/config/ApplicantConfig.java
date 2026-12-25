package com.toto.eai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicantConfig {
    /** 두 테이블의 APPLICANT_KEY에 항상 들어가는 고정값 */
    @Bean
    ApplicantKey applicantKey(@Value("${app.applicant-key}") String key) {
        return new ApplicantKey(key);
    }
}
