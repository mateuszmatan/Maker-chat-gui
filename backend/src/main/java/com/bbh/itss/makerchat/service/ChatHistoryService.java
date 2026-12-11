package com.bbh.itss.makerchat.service;

import com.bbh.itss.makerchat.dto.ChatGroupDTO;
import com.bbh.itss.makerchat.dto.ChatGroupHistoryDTO;
import com.bbh.itss.makerchat.entity.chat.ChatGroup;
import com.bbh.itss.makerchat.mapper.ChatGroupMapper;
import com.bbh.itss.makerchat.repository.ChatGroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;

@Service
@RequiredArgsConstructor
public class ChatHistoryService {

    private final ChatGroupRepository chatGroupRepository;
    private final ChatGroupMapper chatGroupMapper;

    public Page<ChatGroupHistoryDTO> getChatGroupMetadata(Long userId, Pageable pageable) {
        return chatGroupRepository.findByUserId(userId, pageable).map(chatGroupMapper::chatGroupToChatGroupHistoryDTO);
    }

    public ChatGroupDTO getChatGroupMetadata(Long groupId) {
        return chatGroupRepository.findHistoryMetadata(groupId)
                .map(md -> new ChatGroupDTO(md.groupId(),
                        md.domainId(),
                        md.userId(),
                        md.groupName(),
                        md.createdTimestamp(),
                        null,
                        new ArrayList<>()))
                .orElseThrow(() -> new RuntimeException("Chat group metadata not found for group id:" + groupId));
    }

    public ChatGroupDTO getChatGroupWithDetails(Long groupId) {
        ChatGroup chatGroup = chatGroupRepository.findByGroupId(groupId);
        return chatGroupMapper.chatGroupToChatGroupDTO(chatGroup);
    }

}
