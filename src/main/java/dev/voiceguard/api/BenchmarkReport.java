package dev.voiceguard.api;

import java.nio.file.*;
import java.util.Map;
import java.io.IOException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.*;

@RestController
public class BenchmarkReport {
    private final ObjectMapper json;
    public BenchmarkReport(ObjectMapper json) { this.json=json; }
    @GetMapping("/api/v1/benchmarks") Object results() throws IOException {
        Path file=Path.of("benchmarks","results.json");
        if (!Files.isRegularFile(file)) return Map.of("runs",java.util.List.of());
        final int maxBytes = 2 * 1024 * 1024;
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(maxBytes + 1);
            if (bytes.length > maxBytes) throw new IllegalStateException("Benchmark report exceeds 2 MiB");
            return json.readTree(bytes);
        }
    }
}

