package com.bbh.itss.makerchat.service;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason;
import com.bbh.itss.makerchat.repository.FeedbackIssueReasonRepository;

@Service
@RequiredArgsConstructor
public class FeedbackIssueReasonService {
    private final FeedbackIssueReasonRepository feedbackIssueReasonRepository;

    public List<FeedbackIssueReason> getAllReasons() {
        return feedbackIssueReasonRepository.findAll();
    }
}
