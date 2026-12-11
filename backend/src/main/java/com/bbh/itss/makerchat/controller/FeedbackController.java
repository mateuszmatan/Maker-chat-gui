package com.bbh.itss.makerchat.controller;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.bbh.itss.makerchat.dto.FeedbackRequestDTO;
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason;
import com.bbh.itss.makerchat.service.FeedbackIssueReasonService;
import com.bbh.itss.makerchat.service.ResponseFeedbackService;

@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {
    private final FeedbackIssueReasonService feedbackIssueReasonService;
    private final ResponseFeedbackService responseFeedbackService;

    @GetMapping("/reasons")
    public ResponseEntity<List<FeedbackIssueReason>> getAllReasons() {
        return ResponseEntity.ok(feedbackIssueReasonService.getAllReasons());
    }

    @PostMapping
    public ResponseEntity<String> submitFeedback(@RequestBody FeedbackRequestDTO request) {
        responseFeedbackService.submitFeedback(request);
        return ResponseEntity.ok("Thanks for your feedback!");
    }
}
