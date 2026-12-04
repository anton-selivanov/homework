package com.homework.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.homework.util.InstantDeserializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.Instant;

@Configuration
public class JacksonConfig {

	@Bean
	public ObjectMapper objectMapper(Jackson2ObjectMapperBuilder builder) {
		// The builder already applies the spring.jackson.* properties
		// (ISO-8601 dates, UTC) and registers the JavaTimeModule, so the only
		// customization left is the lenient Instant deserializer, which accepts
		// plain (zone-less) date-times and treats them as UTC by contract.
		ObjectMapper objectMapper = builder.build();
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		objectMapper.registerModule(module);
		return objectMapper;
	}

}
