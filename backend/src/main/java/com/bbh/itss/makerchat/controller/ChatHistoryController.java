package com.bbh.itss.makerchat.controller;

import com.bbh.itss.makerchat.dto.ChatGroupDTO;
import com.bbh.itss.makerchat.dto.ChatGroupHistoryDTO;
import com.bbh.itss.makerchat.service.ChatHistoryService;
import com.bbh.itss.makerchat.service.SecurityService;
import com.bbh.itss.makerchat.service.UserService;
import com.bbh.securityrequest.validatesession.UserProfile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/chat-history")
public class ChatHistoryController {

    private final ChatHistoryService chatHistoryService;
    private final SecurityService securityService;
    private final UserService userService;

    @GetMapping(path = "/all")
    public Page<ChatGroupHistoryDTO> getHistory(@PageableDefault(sort = "updatedTimestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        return chatHistoryService.getChatGroupMetadata(userService.findOrCreateUserProfile().getUserId(), pageable);
    }

    @GetMapping(path = "/meta-data/{groupId}")
    public ChatGroupDTO getChatGroupMetaData(@PathVariable Long groupId) {
        return chatHistoryService.getChatGroupMetadata(groupId);
    }

    @GetMapping(path = "/detailed/{groupId}")
    public ChatGroupDTO getChatGroupWithDetails(@PathVariable Long groupId) {
        return chatHistoryService.getChatGroupWithDetails(groupId);
    }

}
