package edu.zjut.edushare.common;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingRequestHeaderException;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Result<Void>> business(ResponseStatusException e) {
        int status = e.getStatusCode().value();
        return ResponseEntity.status(status).body(new Result<>(status, e.getReason(), null));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, IllegalArgumentException.class,
        MethodArgumentTypeMismatchException.class, MissingRequestHeaderException.class})
    ResponseEntity<Result<Void>> invalid(Exception e) {
        return ResponseEntity.badRequest().body(new Result<>(400, "请检查请求参数", null));
    }
}
