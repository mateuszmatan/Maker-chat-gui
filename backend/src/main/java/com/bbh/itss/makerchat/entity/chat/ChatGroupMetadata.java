package com.bbh.itss.makerchat.entity.chat;

import java.time.LocalDateTime;

public record ChatGroupMetadata(Long groupId,
                                Long domainId,
                                String groupName,
                                Long userId,
                                LocalDateTime createdTimestamp) {
}