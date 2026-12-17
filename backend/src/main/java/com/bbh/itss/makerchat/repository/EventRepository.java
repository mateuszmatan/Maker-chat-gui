package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {
    Optional<Event> findByEventId(Long id);

    boolean existsByChatGroupDomainIdAndActiveConfigVersion(Long domainId, Long activeConfigVersion);

    @Query("select distinct e.activeConfigVersion from Event e"
            + " where e.chatGroup.domainId = :domainId and e.activeConfigVersion is not null")
    Set<Long> findUsedConfigVersions(@Param("domainId") Long domainId);

    boolean existsByChatGroupDomainId(Long domainId);

    @Query("select e.chatGroup.domainId as domainId, count(e) as prompts, max(e.requestTimestamp) as lastPrompt from Event e"
            + " where e.chatGroup.domainId is not null group by e.chatGroup.domainId")
    List<DomainActivity> findDomainActivity();

    interface DomainActivity {
        Long getDomainId();

        Long getPrompts();

        LocalDateTime getLastPrompt();
    }
}
