package dev.voiceguard.api;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.cfg.*;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.*;

@Configuration
public class JsonInput {
    @Bean Jackson2ObjectMapperBuilderCustomizer strictInput() {
        return builder -> {
            builder.deserializerByType(Instant.class, new JsonDeserializer<Instant>() {
                @Override public Instant deserialize(JsonParser parser, DeserializationContext ctx) throws IOException {
                    if (parser.hasToken(JsonToken.VALUE_STRING)) {
                        try { return Instant.parse(parser.getText()); } catch (DateTimeParseException ignored) { }
                    }
                    throw InvalidFormatException.from(parser,"expected ISO-8601 instant",null,Instant.class);
                }
            });
            builder.postConfigurer(mapper -> {
                var strings = mapper.coercionConfigFor(LogicalType.Textual);
                for (var shape : new CoercionInputShape[]{CoercionInputShape.Integer,CoercionInputShape.Float,CoercionInputShape.Boolean})
                    strings.setCoercion(shape,CoercionAction.Fail);
            });
        };
    }
}

