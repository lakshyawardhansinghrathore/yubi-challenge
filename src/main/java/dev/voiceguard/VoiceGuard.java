package dev.voiceguard;

import dev.voiceguard.core.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;

@SpringBootApplication
public class VoiceGuard {
    public static void main(String[] args) {
        var app = SpringApplication.run(VoiceGuard.class, args);
        var env = app.getEnvironment();
        if (env.getProperty("voiceguard.experiment", Boolean.class, false)
                || env.getProperty("voiceguard.evaluate", Boolean.class, false)) app.close();
    }
    @Bean PolicyBook policyBook(@Value("${voiceguard.catalog:classpath:policies.json}") Resource catalog) throws IOException {
        try (var in = catalog.getInputStream()) { return new PolicyBook(in); }
    }
    @Bean ContextAnalyzer contextAnalyzer() { return ContextAnalyzer.offline(); }
    @Bean AuditEngine engine(PolicyBook book, ContextAnalyzer advisor) { return new AuditEngine(book, advisor); }
}

