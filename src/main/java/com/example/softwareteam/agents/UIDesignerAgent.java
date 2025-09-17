package com.example.softwareteam.agents;

import com.embabel.agent.api.common.Ai;
import com.embabel.common.ai.model.LlmOptions;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.stream.Collectors;

/**
 * A "tool" that encapsulates the responsibilities of a UI/UX Designer.
 * It is a standard Spring bean, not an Embabel agent.
 */
@Component
public class UIDesignerAgent {

    private static final Logger logger = LoggerFactory.getLogger(UIDesignerAgent.class);

    private final String outputDirectory;
    private final ObjectMapper objectMapper;
    private final Ai ai;

    public record UIDesignDeliverables(
        @JsonProperty("user_flow_diagram") String userFlowDiagram,
        @JsonProperty("ui_mockups") String uiMockups,
        @JsonProperty("figma_export_json") String figmaExportJson
    ) {}

    public UIDesignerAgent(
            @Value("${app.output-directory}") String outputDirectory,
            ObjectMapper objectMapper,
            Ai ai) {
        this.outputDirectory = outputDirectory;
        this.objectMapper = objectMapper;
        this.ai = ai;
    }

    public UIDesignDeliverables createDesign(String productOwnerContent) throws IOException {
        logger.info("UI/UX Designer Tool: Creating user flow, mockups, and Figma export.");

        String promptTemplate = loadPrompt("uidesigner/design_prompt.txt");
        String prompt = String.format(promptTemplate, productOwnerContent);

        LlmOptions options = LlmOptions.withAutoLlm().withTimeout(Duration.ofMinutes(4));

        UIDesignDeliverables design = this.ai.withLlm(options).createObject(prompt, UIDesignDeliverables.class);
        logger.info("Successfully generated UI design from LLM.");

        Path uiOutputPath = Paths.get(outputDirectory, "ui-ux-design");
        Files.createDirectories(uiOutputPath);

        String uiDesignContent = String.format("""
                # UI/UX Design\n\n## User Flow Diagram (Mermaid)\n```mermaid\n%s\n```\n\n## UI Mockups (Material-UI)\n%s
                """,
                design.userFlowDiagram(),
                design.uiMockups());

        Path designDocPath = uiOutputPath.resolve("ui-design.md");
        Files.writeString(designDocPath, uiDesignContent);
        logger.info("Successfully wrote UI/UX Design to {}", designDocPath);

        Path figmaExportPath = uiOutputPath.resolve("figma-export.json");
        Files.writeString(figmaExportPath, design.figmaExportJson());
        logger.info("Successfully wrote Figma export JSON to {}", figmaExportPath);

        return design;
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
