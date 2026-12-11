package com.bbh.itss.makerchat.dto;

public record ChatRequest(String question, Long groupId, Long domainId) {
}