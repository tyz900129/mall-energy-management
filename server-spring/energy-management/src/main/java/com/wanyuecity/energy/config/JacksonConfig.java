package com.wanyuecity.energy.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 统一 LocalDateTime 出入参格式为 yyyy-MM-dd HH:mm:ss。
 * 入参同时兼容 ISO（2026-12-07T10:00:00 / 2026-12-07T10:00），避免前端回传时 500。
 */
@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter[] IN = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    };

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer localDateTimeFormatter() {
        return builder -> {
            SimpleModule module = new SimpleModule();
            module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(OUT));
            module.addDeserializer(LocalDateTime.class, new JsonDeserializer<>() {
                @Override
                public LocalDateTime deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
                    String text = p.getValueAsString();
                    if (text == null || text.isBlank()) {
                        return null;
                    }
                    String v = text.trim();
                    for (DateTimeFormatter f : IN) {
                        try {
                            return LocalDateTime.parse(v, f);
                        } catch (Exception ignored) {
                            // 尝试下一种格式
                        }
                    }
                    throw new IOException("无法解析时间：" + v);
                }
            });
            builder.modulesToInstall(module);
        };
    }
}
