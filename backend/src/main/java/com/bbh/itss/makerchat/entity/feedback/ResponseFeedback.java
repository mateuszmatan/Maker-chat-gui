package com.bbh.itss.makerchat.entity.feedback;

import static jakarta.persistence.GenerationType.IDENTITY;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "RESPONSE_FEEDBACK")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ResponseFeedback {
    @Id
    @GeneratedValue(strategy = IDENTITY)
    @Column(name = "FEEDBACK_ID")
    private Long feedbackId;
    @Column(name = "EVENT_ID", nullable = false, unique = true)
    private Long eventId;
    @Column(name = "IS_POSITIVE", nullable = false)
    private Integer isPositive;
    @Column(name = "ISSUE_REASON_ID")
    private Long issueReasonId;
    @Column(name = "\"COMMENT\"")
    private String comment;
    @CreationTimestamp
    @Column(name = "CREATED_TIMESTAMP", updatable = false)
    private LocalDateTime createdTimestamp;
    @Column(name = "CREATED_BY")
    private String createdBy;
    @UpdateTimestamp
    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;
    @Column(name = "UPDATED_BY")
    private String updatedBy;
}