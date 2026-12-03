package com.example.takeaway;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.Map;
public class ApiError extends RuntimeException {
 public final int status; public ApiError(int status,String message){super(message);this.status=status;}
}
@RestControllerAdvice class Errors {
 @ExceptionHandler(ApiError.class) ResponseEntity<?> api(ApiError error){return ResponseEntity.status(error.status).body(Map.of("message",error.getMessage()));}
 @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,org.springframework.http.converter.HttpMessageNotReadableException.class,IllegalArgumentException.class}) ResponseEntity<?> bad(Exception e){return ResponseEntity.badRequest().body(Map.of("message","请求字段不完整或格式错误"));}
 @ExceptionHandler(Exception.class) ResponseEntity<?> unexpected(Exception e){org.slf4j.LoggerFactory.getLogger(Errors.class).error("API failure",e);return ResponseEntity.internalServerError().body(Map.of("message","服务暂不可用，请稍后查询订单确认结果"));}
}
