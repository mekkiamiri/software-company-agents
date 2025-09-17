package com.example.softwareteam.configuration;

import com.embabel.agent.config.models.OpenAiCompatibleModelFactory;
import com.embabel.common.ai.model.Llm;
import com.embabel.common.ai.model.LlmOptions;
import com.embabel.common.ai.model.OptionsConverter;
import com.embabel.common.ai.model.PerTokenPricingModel;
import io.micrometer.observation.ObservationRegistry;
import org.jetbrains.annotations.NotNull;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.support.RetryTemplate;

/**
 * Registers a custom OpenAI-compatible LLM as a Spring bean, following the pattern
 * from the official Embabel documentation.
 */
@Configuration
public class CustomOpenAiModels extends OpenAiCompatibleModelFactory {

    private final String modelName;

    /**
     * Constructor receives configuration from application.yml and passes it to the superclass.
     */
    public CustomOpenAiModels(
            @Value("${embabel.custom-llm.base-url}") String baseUrl,
            @Value("${embabel.custom-llm.api-key}") String apiKey,
            ObservationRegistry observationRegistry,
            @Value("${embabel.custom-llm.model}") String modelName) {
        super(baseUrl, apiKey, null, null, observationRegistry);
        this.modelName = modelName;
    }

    /**
     * Defines the custom LLM bean.
     */
    @Bean
    public Llm CustomOpenAiLLM() {
        Llm customOpenAiCompatible = openAiCompatibleLlm(
                this.modelName,
                new PerTokenPricingModel(0.0, 0.0), // pricingModel - can be added if known
                "CustomOpenAiCompatible", // A custom provider name
                null, // knowledgeCutoffDate - can be added if known
                new DefaultOptionsConverter(), // optionsConverter - null uses the default
                new RetryTemplate() // retryTemplate - can be configured if needed
        );
        // Call the superclass method to create the Llm bean
        return customOpenAiCompatible;
    }


    /**
     * A default implementation of OptionsConverter to satisfy the non-null requirement
     * of the Kotlin superclass.
     */
    private static class DefaultOptionsConverter implements OptionsConverter<OpenAiChatOptions> {
        @NotNull
        @Override
        public OpenAiChatOptions convertOptions(@NotNull LlmOptions options) {
            var builder = OpenAiChatOptions.builder();
            if (options.getTemperature() != null) {
                builder.temperature(options.getTemperature());
            }
            if (options.getTopP() != null) {
                builder.topP(options.getTopP());
            }

            if (options.getMaxTokens() != null) {
                builder.maxTokens(options.getMaxTokens());
            } else {
                builder.maxTokens(65530);
            }
            builder.streamUsage(true);
            return builder.build();
        }
    }



}
