package com.bbh.itss.makerchat.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import com.bbh.itss.makerchat.entity.feedback.ResponseFeedback;

public interface ResponseFeedbackRepository extends JpaRepository<ResponseFeedback, Long> {}
