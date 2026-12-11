package com.bbh.itss.makerchat.controller.advice;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.bbh.itss.makerchat.controller.FeedbackController;
import com.bbh.itss.makerchat.service.exception.FeedbackAlreadyExistsException;

@RestControllerAdvice(assignableTypes = FeedbackController.class)
public class FeedbackExceptionHandler {

    @ExceptionHandler(FeedbackAlreadyExistsException.class)
    public ResponseEntity<String> feedbackAlreadyExistsException(FeedbackAlreadyExistsException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
    }

}
