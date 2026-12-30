package com.evalengine.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI evalEngineOpenApi(AppProperties properties) {
        return new OpenAPI()
                .info(new Info()
                        .title("LLM Code Evaluation Engine API")
                        .version(properties.appVersion())
                        .description("REST API for generating Java 21 candidate solutions, running test-case evaluation in an isolated worker, collecting structured human preference reviews, and exporting SFT/DPO JSONL datasets.")
                        .contact(new Contact().name("Sanjana Kumari").url("https://github.com/sanjanaarathore")));
    }
}
