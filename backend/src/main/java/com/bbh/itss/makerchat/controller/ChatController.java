package com.bbh.itss.makerchat.controller;

import com.bbh.itss.makerchat.dto.ChatRequest;
import com.bbh.itss.makerchat.dto.ChatResponse;
import com.bbh.itss.makerchat.service.ChatRequestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatRequestService chatRequestService;

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest request) {
        return chatRequestService.processChatRequest(request);
    }

}