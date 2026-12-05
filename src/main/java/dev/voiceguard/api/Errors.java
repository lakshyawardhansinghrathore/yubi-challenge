package dev.voiceguard.api;

import dev.voiceguard.store.Audits;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class Errors {
    @ExceptionHandler({HttpMessageNotReadableException.class,IllegalArgumentException.class,MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> invalid() { return message(400,"invalid request"); }
    @ExceptionHandler(Audits.Missing.class) ResponseEntity<?> missing() { return message(404,"unknown audit"); }
    @ExceptionHandler(Audits.Conflict.class) ResponseEntity<?> conflict() { return message(409,"call ID already used for different content"); }
    @ExceptionHandler(BodyLimit.TooLarge.class) ResponseEntity<?> large() { return message(413,"request exceeds 1 MiB"); }
    @ExceptionHandler(IllegalStateException.class) ResponseEntity<?> failed() { return message(500,"processing error"); }
    private ResponseEntity<?> message(int status, String error) { return ResponseEntity.status(status).body(Map.of("error",error)); }
}

