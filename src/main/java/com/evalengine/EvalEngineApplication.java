package com.evalengine;

import com.evalengine.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class EvalEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(EvalEngineApplication.class, args);
    }
}
