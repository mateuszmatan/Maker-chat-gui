package com.bbh.itss.makerchat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason;

public interface FeedbackIssueReasonRepository extends JpaRepository<FeedbackIssueReason, Long> {
}
