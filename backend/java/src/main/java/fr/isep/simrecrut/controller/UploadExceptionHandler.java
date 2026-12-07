package fr.isep.simrecrut.controller;

import fr.isep.simrecrut.dto.identity.RegistrationDtos.ApiResponse;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** Multipart size checks run before Spring has selected a controller. */
@Profile("!resume-workspace")
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class UploadExceptionHandler {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> tooLarge() {
        return ResponseEntity.status(413).cacheControl(CacheControl.noStore())
                .body(ApiResponse.failure(413, "The PDF must be 10 MB or smaller.", false));
    }
}
