package com.jobflow;

import com.jobflow.config.JobFlowProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the JobFlow application.
 *
 * <p>The same codebase runs in two profiles:
 * <ul>
 *   <li>{@code api}: runs the REST API, Spring Security, and the recurring job scheduler.</li>
 *   <li>{@code worker}: runs as a non-web background worker claiming and executing jobs.</li>
 * </ul>
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(JobFlowProperties.class)
public class JobFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobFlowApplication.class, args);
    }
}
