package com.cubs.core.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * A single {@link Clock} so that lockout windows and audit timestamps can be driven by a fixed
 * clock in tests instead of by the wall.
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
