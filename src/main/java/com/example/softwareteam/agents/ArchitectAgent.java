package com.example.softwareteam.agents;

import com.embabel.agent.api.common.Ai;
import com.embabel.common.ai.model.LlmOptions;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * A "tool" that encapsulates the responsibilities of an Architect.
 * It is a standard Spring bean, not an Embabel agent.
 */
@Component
public class ArchitectAgent {

    private static final Logger logger = LoggerFactory.getLogger(ArchitectAgent.class);

    private final String outputDirectory;
    private final ObjectMapper objectMapper;
    private final Ai ai;

    // Updated data structure to map user stories to specific files
    public record SystemDesign(
        @JsonProperty("technology_stack") List<String> technologyStack,
        @JsonProperty("api_definitions") String apiDefinitions,
        @JsonProperty("data_model") String dataModel,
        @JsonProperty("story_to_file_mapping") Map<String, List<String>> storyToFileMapping
    ) {}

    public ArchitectAgent(
            @Value("${app.output-directory}") String outputDirectory,
            ObjectMapper objectMapper,
            Ai ai) {
        this.outputDirectory = outputDirectory;
        this.objectMapper = objectMapper;
        this.ai = ai;
    }

    public SystemDesign designArchitecture(String fullContext, String feedback) throws IOException {
        logger.info("Architect Tool: Designing system architecture with story-to-file mapping.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String revisionInstruction = "";
        if (feedback != null && !feedback.isBlank()) {
            revisionInstruction = String.format("\n\nYou must REVISE the previous design based on the following feedback:\n---\n%s\n---", feedback);
        }

        String prompt = String.format("""
                As a professional full-stack software architect, your task is to create a detailed technical design for a complete application based on the provided project context.
                Your output must be a single JSON object that conforms to the SystemDesign schema.

                The application will have a backend (Java/Spring Boot/DDD/Docker) and a frontend (Next.js/Material-UI).

                Your design must include:
                1.  `technology_stack`: A list of strings identifying all core technologies.
                2.  `api_definitions`: A markdown section detailing the RESTful API endpoints.
                3.  `data_model`: A markdown section describing the necessary database tables.
                4.  `story_to_file_mapping`: A JSON object where each key is a concise summary of a user story from the context, and the value is a list of all the file paths that need to be created or modified to implement that specific story. This MUST include `pom.xml`, a `Containerfile` for the backend, and a `podman-compose.yml` to run the backend and frontend services together.
                %s

                Full Project Context (Source Documents, PRD, and User Stories):
                --- 
                %s
                """, revisionInstruction, fullContext);

        SystemDesign systemDesign = this.ai.withLlm(options).createObject(prompt, SystemDesign.class);
        logger.info("Successfully generated full-stack system design from LLM.");

        // Save artifacts
        Path designDir = Paths.get(outputDirectory, "5-system-design");
        Files.createDirectories(designDir);
        String designContent = String.format("""
                # System Design
                
                ## Technology Stack
                - %s
                
                ## API Definitions
                %s
                
                ## Data Model
                %s
                """, String.join("\n- ", systemDesign.technologyStack()), systemDesign.apiDefinitions(), systemDesign.dataModel());
        
        Files.writeString(designDir.resolve("system-design.md"), designContent);
        // Save the full design, including the mapping, as a JSON file for the developer
        Files.writeString(designDir.resolve("system-design.json"), objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(systemDesign));
        logger.info("Architect Tool finished. System design artifacts saved to {}", designDir);

        return systemDesign;
    }

    public String verifyArchitecture(SystemDesign design) {
        logger.info("Architect Tool: Performing AI self-verification of system design.");
        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(15));

        String designContent = String.format("""
                # System Design
                ## Technology Stack
                - %s
                ## API Definitions
                %s
                ## Data Model
                %s
                ## Story to File Mapping
                %s
                """, String.join("\n- ", design.technologyStack()), design.apiDefinitions(), design.dataModel(), design.storyToFileMapping().toString());

        String verificationPrompt = String.format("""
                You are a principal solutions architect. Review the following system design for coherence and completeness.
                - Is the technology stack appropriate?
                - Are the API endpoints logical?
                - Is the data model well-structured?
                - Does the `story_to_file_mapping` correctly and comprehensively associate user stories with the files needed to implement them? This MUST include containerization files like `Containerfile` and `podman-compose.yml`.
                Provide a concise list of critical feedback for improvement. If the design is solid, respond with ONLY the word "OK".
                SYSTEM DESIGN TO REVIEW:
                ---
                %s
                ---
                """, designContent);

        return this.ai.withLlm(options).generateText(verificationPrompt);
    }
}
