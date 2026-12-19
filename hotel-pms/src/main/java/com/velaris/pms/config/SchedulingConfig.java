package com.velaris.pms.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduled jobs (deleting expired guest messages). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
