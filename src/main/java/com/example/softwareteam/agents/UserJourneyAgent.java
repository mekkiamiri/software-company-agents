package com.example.softwareteam.agents;

import com.embabel.agent.api.common.Ai;
import com.embabel.common.ai.model.LlmOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;

/**
 * A "tool" that encapsulates the responsibilities of a UX Strategist, defining user journeys.
 * It is a standard Spring bean, not an Embabel agent.
 */
@Component
public class UserJourneyAgent {

    private static final Logger logger = LoggerFactory.getLogger(UserJourneyAgent.class);

    private final String outputDirectory;
    private final Ai ai;

    // Result object containing the generated user journeys
    public record UserJourneyResult(String userJourneysContent) {}

    public UserJourneyAgent(
            @Value("${app.output-directory}") String outputDirectory,
            Ai ai) {
        this.outputDirectory = outputDirectory;
        this.ai = ai;
    }

    /**
     * The single public method that executes the user journey definition workflow.
     * @param fullContext The combined content from the PRD, User Stories, and Event Storming.
     * @return A result object containing the generated user journeys.
     * @throws IOException if there is a file access error.
     */
    public UserJourneyResult defineUserJourneys(String fullContext, String feedback) throws IOException {
        logger.info("User Journey Tool: Defining user journeys based on full context.");

        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String revisionInstruction = "";
        if (feedback != null && !feedback.isBlank()) {
            revisionInstruction = String.format("""

                    You must REVISE the previous user journeys based on the following feedback:
                    ---
                    %s
                    ---
                    """, feedback);
        }

        // Step 1: Identify the key personas to generate journeys for
        String personaIdentificationPrompt = String.format("""
                Based on the following project context, identify the key user personas.
                Your output should be ONLY a comma-separated list of persona names (e.g., "Registered User, Administrator, Guest").

                PROJECT CONTEXT:
                %s
                --- 
                %s
                """, revisionInstruction, fullContext);
        String personaListStr = this.ai.withLlm(options).generateText(personaIdentificationPrompt).trim();
        String[] personas = personaListStr.split(",\\s*");
        logger.info("Identified {} personas for user journey mapping: {}", personas.length, Arrays.toString(personas));

        // Step 2: Generate a journey map for each persona individually
        StringBuilder combinedJourneys = new StringBuilder("# User Journey Maps\n\n");
        for (String persona : personas) {
            logger.info("Generating user journey for persona: {}", persona);
            String journeyPrompt = String.format("""
                    As a professional UX strategist, create a single User Journey Map in Markdown format for the persona: "%s".
                    Base the journey on the provided project context. Map out their journey to achieve their primary goal, detailing their actions, thoughts, and feelings at each step.

                    %s
                    Full Project Context:
                    --- 
                    %s
                    """, persona, revisionInstruction, fullContext);
            String singleJourneyContent = this.ai.withLlm(options).generateText(journeyPrompt);
            combinedJourneys.append("## Journey for: ").append(persona).append("\n\n");
            combinedJourneys.append(singleJourneyContent).append("\n\n");
        }

        // Create the dedicated output sub-folder
        Path userJourneyOutputPath = Paths.get(outputDirectory, "4-user-journeys");
        Files.createDirectories(userJourneyOutputPath);

        // Write the generated content to a file
        Path userJourneysPath = userJourneyOutputPath.resolve("user-journeys.md");
        Files.writeString(userJourneysPath, combinedJourneys.toString());
        logger.info("Successfully wrote User Journeys to {}", userJourneysPath);

        return new UserJourneyResult(combinedJourneys.toString());
    }

    public String verifyUserJourneys(String userJourneysContent) {
        logger.info("User Journey Tool: Performing AI self-verification of user journeys.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String verificationPrompt = String.format("""
                You are a senior UX strategist. Review the following User Journey Maps for clarity, logic, and completeness.
                - Does each journey map clearly follow a user persona through a key task?
                - Are the steps (actions, thoughts, feelings) logical and realistic?
                - Are there any obvious gaps or inconsistencies in the user's path?
                Provide a concise list of critical feedback for improvement. If the journeys are well-defined, respond with ONLY the word "OK".
                
                USER JOURNEYS TO REVIEW:
                ---
                %s
                ---
                """, userJourneysContent);

        return this.ai.withLlm(options).generateText(verificationPrompt);
    }
}
