package com.example.softwareteam.agents;

import com.embabel.agent.api.common.Ai;
import com.embabel.common.ai.model.LlmOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * A "tool" that encapsulates the responsibilities of a Product Owner.
 * It is a standard Spring bean, not an Embabel agent.
 */
@Component
public class ProductOwnerAgent {

    private static final Logger logger = LoggerFactory.getLogger(ProductOwnerAgent.class);

    private final String outputDirectory;
    private final Ai ai;

    public record ProductOwnerResult(String prdContent, String userStoriesContent) {}

    public ProductOwnerAgent(
            @Value("${app.output-directory}") String outputDirectory,
            Ai ai) {
        this.outputDirectory = outputDirectory;
        this.ai = ai;
    }

    public String generatePrdDocument(String combinedContent, String feedback) throws IOException {
        logger.info("Product Owner Tool: Generating PRD document.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String prdPrompt;
        if (feedback != null && !feedback.isBlank()) {
            logger.info("Revising PRD based on feedback.");
            String promptTemplate = loadPrompt("productowner/prd_prompt.txt");
            prdPrompt = String.format(promptTemplate, combinedContent, feedback);
        } else {
            String promptTemplate = loadPrompt("productowner/prd_prompt_initial.txt");
            prdPrompt = String.format(promptTemplate, combinedContent);
        }
        String prdContent = this.ai.withLlm(options).generateText(prdPrompt);
        logger.info("Generated PRD document content.");
        return prdContent;
    }

    public String generateUserStories(String combinedContent, /*String prdContent, */ String feedback) throws IOException {
        logger.info("Product Owner Tool: Generating User Stories.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String personaPromptTemplate = loadPrompt("productowner/persona_identification_prompt.txt");
        String personaIdentificationPrompt = String.format(personaPromptTemplate, combinedContent);
        String personaListStr = this.ai.withLlm(options).generateText(personaIdentificationPrompt).trim().replace("\"", "");
        String[] personas = personaListStr.split(",\\s*");
        logger.info("Identified {} personas for user story generation: {}", personas.length, Arrays.toString(personas));

        StringBuilder combinedStories = new StringBuilder("# User Stories\n\n");
        for (String persona : personas) {
            logger.info("Generating user stories for persona: {}", persona);
            String userStoriesPrompt;
            if (feedback != null && !feedback.isBlank()) {
                String promptTemplate = loadPrompt("productowner/full_spec_prompt.txt");
                userStoriesPrompt = String.format(promptTemplate, persona, persona, combinedContent, feedback);
            } else {
                String promptTemplate = loadPrompt("productowner/full_spec_prompt_initial.txt");
                userStoriesPrompt = String.format(promptTemplate, persona, persona, combinedContent);
            }
            String singlePersonaStories = this.ai.withLlm(options).generateText(userStoriesPrompt);
            combinedStories.append("## Stories for: ").append(persona).append("\n\n");
            combinedStories.append(singlePersonaStories).append("\n\n");
        }
        String userStoriesContent = combinedStories.toString();
        logger.info("Generated all User Stories content.");
        return userStoriesContent;
    }

    public String verifyDocuments(/*String prdContent, */String userStoriesContent) throws IOException {
        logger.info("Product Owner Tool: Performing AI self-verification of generated documents.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String promptTemplate = loadPrompt("productowner/verification_prompt.txt");
        String verificationPrompt = String.format(promptTemplate, /*prdContent,*/ userStoriesContent);

        String verificationFeedback = this.ai.withLlm(options).generateText(verificationPrompt);
        logger.info("AI verification feedback received.");
        return verificationFeedback;
    }

    private String loadPrompt(String name) throws IOException {
        String resourcePath = "/prompts/" + name;
        try (InputStream inputStream = getClass().getResourceAsStream(resourcePath)) {
            if (inputStream == null) {
                throw new IOException("Prompt file not found: " + resourcePath);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        }
    }
}
