package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.chat.ChatGroup;
import com.bbh.itss.makerchat.entity.chat.ChatGroupMetadata;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ChatGroupRepository extends JpaRepository<ChatGroup, Long> {

    Page<ChatGroup> findByUserId(Long userId, Pageable pageable);

    ChatGroup findByGroupId(Long groupId);

    @Query("select new com.bbh.itss.makerchat.entity.chat.ChatGroupMetadata(cg.groupId,cg.domainId, cg.groupName, cg.userId, cg.createdTimestamp) " +
            "from ChatGroup cg where cg.groupId = :groupId")
    Optional<ChatGroupMetadata> findHistoryMetadata(@Param("groupId") Long groupId);

}
