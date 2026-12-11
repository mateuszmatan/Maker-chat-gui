package com.bbh.itss.makerchat.dto;

import java.time.LocalDateTime;

public record ChatGroupHistoryDTO(Long groupId,
                                  Long domainId,
                                  Long userId,
                                  String groupName,
                                  LocalDateTime createdTimestamp) {
}
