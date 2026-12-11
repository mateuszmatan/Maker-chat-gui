package com.bbh.itss.makerchat.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import com.bbh.itss.makerchat.dto.FeedbackRequestDTO;
import com.bbh.itss.makerchat.entity.feedback.ResponseFeedback;
import com.bbh.itss.makerchat.repository.ResponseFeedbackRepository;
import com.bbh.itss.makerchat.service.exception.FeedbackAlreadyExistsException;

@Service
@RequiredArgsConstructor
public class ResponseFeedbackService {

    private final ResponseFeedbackRepository repository;
    private final UserService userService;

    public ResponseFeedback submitFeedback(FeedbackRequestDTO request) {

        if (!request.isPositive() && request.getIssueReasonId() == null ) {
            throw new IllegalArgumentException(
                    "An issue reason is required to submit negative feedback"
            );
        }

        String userLanId = userService.findOrCreateUserProfile().getUserLanId();

        ResponseFeedback feedback = ResponseFeedback.builder()
                .eventId(request.getEventId())
                .isPositive(request.isPositive() ? 1 : 0)
                .issueReasonId(request.getIssueReasonId())
                .comment(request.getComment())
                .createdBy(userLanId)
                .build();
        try {
            return repository.save(feedback);
        } catch (DataIntegrityViolationException e) {
            throw new FeedbackAlreadyExistsException(
                    "Feedback already submitted for this answer.");
        }
    }
}