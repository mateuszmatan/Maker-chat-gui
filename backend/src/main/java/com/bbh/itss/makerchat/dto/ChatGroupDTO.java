package com.bbh.itss.makerchat.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ChatGroupDTO(Long groupId,
                           Long domainId,
                           Long userId,
                           String groupName,
                           LocalDateTime createdTimestamp,
                           LocalDateTime updatedTimestamp,
                           List<EventDTO> chatGroupEvents) {
}
