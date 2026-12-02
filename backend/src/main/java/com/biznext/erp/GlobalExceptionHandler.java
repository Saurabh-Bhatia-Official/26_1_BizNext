package com.biznext.erp;

import com.biznext.customer.CustomerApiException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(CustomerApiException.class)
    public ResponseEntity<ApiErrorResponse> handleCustomerApiException(CustomerApiException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), safeMessage(error.getDefaultMessage(), "Invalid value."));
        }
        for (ObjectError error : ex.getBindingResult().getGlobalErrors()) {
            fieldErrors.putIfAbsent(error.getObjectName(), safeMessage(error.getDefaultMessage(), "Invalid request."));
        }
        String message = fieldErrors.size() == 1
                ? fieldErrors.values().iterator().next()
                : "Validation failed for one or more fields.";
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodValidation(HandlerMethodValidationException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (ParameterValidationResult result : ex.getAllValidationResults()) {
            String paramName = result.getMethodParameter().getParameterName();
            if (paramName == null || paramName.isBlank()) {
                paramName = "parameter";
            }
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                fieldErrors.putIfAbsent(paramName, safeMessage(error.getDefaultMessage(), "Invalid parameter value."));
            }
        }
        String message = fieldErrors.size() == 1
                ? fieldErrors.values().iterator().next()
                : "Request parameter validation failed.";
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolationException(ConstraintViolationException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath() == null ? "parameter" : violation.getPropertyPath().toString();
            int dot = path.lastIndexOf('.');
            String field = dot >= 0 && dot < path.length() - 1 ? path.substring(dot + 1) : path;
            fieldErrors.putIfAbsent(field, safeMessage(violation.getMessage(), "Invalid value."));
        }
        String message = fieldErrors.size() == 1
                ? fieldErrors.values().iterator().next()
                : "Validation failed for one or more parameters.";
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        Throwable cause = ex.getCause();
        if (cause instanceof InvalidFormatException ife) {
            String field = extractJsonPath(ife);
            String msg = ife.getTargetType() != null && ife.getTargetType().isEnum()
                    ? "Invalid value for '" + field + "'."
                    : "Invalid data type for '" + field + "'.";
            fieldErrors.put(field, msg);
            return build(HttpStatus.BAD_REQUEST, msg, request, fieldErrors);
        }
        if (cause instanceof MismatchedInputException mie) {
            String field = extractJsonPath(mie);
            if (!field.isBlank()) {
                String msg = "Invalid data type or structure for '" + field + "'.";
                fieldErrors.put(field, msg);
                return build(HttpStatus.BAD_REQUEST, msg, request, fieldErrors);
            }
        }
        return build(HttpStatus.BAD_REQUEST, "Malformed JSON request body or invalid data type.", request, fieldErrors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String name = ex.getName() == null ? "parameter" : ex.getName();
        String msg = "Invalid value for parameter '" + name + "'.";
        return build(HttpStatus.BAD_REQUEST, msg, request, Map.of(name, msg));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(MissingServletRequestParameterException ex, HttpServletRequest request) {
        String name = ex.getParameterName();
        String msg = "Required parameter '" + name + "' is missing.";
        return build(HttpStatus.BAD_REQUEST, msg, request, Map.of(name, msg));
    }

    @ExceptionHandler({MissingRequestHeaderException.class, MissingPathVariableException.class})
    public ResponseEntity<ApiErrorResponse> handleMissingRequestPart(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "A required request parameter or header is missing.", request, Map.of());
    }

    @ExceptionHandler(DateTimeParseException.class)
    public ResponseEntity<ApiErrorResponse> handleDateTimeParse(DateTimeParseException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "Invalid date/time format. Expected ISO-8601 format.", request, Map.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(DataIntegrityViolationException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "The request conflicts with an existing record or violates a data constraint.", request, Map.of());
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MaxUploadSizeExceededException.class})
    public ResponseEntity<ApiErrorResponse> handleUploadRequest(Exception ex, HttpServletRequest request) {
        String msg = ex instanceof MaxUploadSizeExceededException
                ? "Uploaded file exceeds the maximum allowed size of 5 MB."
                : "A required request part is missing.";
        return build(HttpStatus.BAD_REQUEST, msg, request, Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method '" + ex.getMethod() + "' is not supported for this endpoint.", request, Map.of());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported content type.", request, Map.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        if (ex.getMessage() != null) {
            String msg = ex.getMessage().toLowerCase();
            if (msg.contains("duplicate") || msg.contains("already exists")) {
                status = HttpStatus.CONFLICT;
            } else if (msg.contains("not found")) {
                status = HttpStatus.NOT_FOUND;
            } else if (msg.contains("invalid username or password")) {
                status = HttpStatus.UNAUTHORIZED;
            } else if (msg.contains("forbidden") || msg.contains("does not belong")) {
                status = HttpStatus.FORBIDDEN;
            }
        }
        return build(status, safeMessage(ex.getMessage(), "Invalid request."), request, Map.of());
    }

    @ExceptionHandler(EmptyResultDataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleEmptyResult(EmptyResultDataAccessException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "Requested record was not found.", request, Map.of());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiErrorResponse> handleNoSuchElement(NoSuchElementException ex, HttpServletRequest request) {
        String msg = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "Requested record was not found.";
        return build(HttpStatus.NOT_FOUND, msg, request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        logger.error("Unhandled API request failure at {}: {}", request == null ? "" : request.getRequestURI(), ex.getClass().getSimpleName());
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected server error occurred.", request, Map.of());
    }

    private static ResponseEntity<ApiErrorResponse> build(HttpStatus status, String message, HttpServletRequest request, Map<String, String> fieldErrors) {
        String path = request == null ? "" : request.getRequestURI();
        ApiErrorResponse body = ApiErrorResponse.of(status.value(), status.getReasonPhrase(), message, path, fieldErrors);
        return ResponseEntity.status(status).body(body);
    }

    private static String extractJsonPath(JsonMappingException ex) {
        if (ex.getPath() == null || ex.getPath().isEmpty()) {
            return "body";
        }
        return ex.getPath().stream()
                .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                .collect(Collectors.joining("."))
                .replace(".[", "[");
    }

    private static String safeMessage(String message, String fallback) {
        return message == null || message.isBlank() ? fallback : message;
    }
}
