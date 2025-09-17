package com.example.softwareteam;

import com.example.softwareteam.configuration.CustomOpenAiModels;
import com.embabel.agent.config.annotation.EnableAgents;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Main application class.
 * The @EnableAgents annotation is required to enable the Embabel framework.
 */
@SpringBootApplication
@EnableAgents
@Import(CustomOpenAiModels.class) // Explicitly import the custom model configuration
public class SoftwareCompanyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SoftwareCompanyApplication.class, args);
    }

}
