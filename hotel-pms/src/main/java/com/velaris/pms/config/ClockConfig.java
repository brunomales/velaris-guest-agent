package com.velaris.pms.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One shared clock for the whole application.
 * All "today" calculations use this clock, so tests can replace it with a fixed date.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${hotel.timezone}") String timezone) {
        return Clock.system(ZoneId.of(timezone));
    }
}
