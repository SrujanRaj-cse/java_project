package com.example.tradeorder.matching;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MatchingConfiguration {
    @Bean
    MatchingEngine matchingEngine() {
        return new MatchingEngine();
    }
}
