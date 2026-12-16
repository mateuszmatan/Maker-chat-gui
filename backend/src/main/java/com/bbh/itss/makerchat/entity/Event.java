package com.bbh.itss.makerchat.entity;


import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;
import com.bbh.itss.makerchat.entity.chat.ChatGroup;


@Entity
@Table(name = "FCT_EVENT_LOG")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Accessors(chain = true)
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EVENT_ID", nullable = false)
    private Long eventId;

    @Column(name = "SESSION_ID", nullable = false)
    private String sessionId;

    @Column(name = "REQUEST_ID", nullable = false)
    private String requestId;

    @Column(name = "REQUEST_TIMESTAMP", nullable = false)
    private LocalDateTime requestTimestamp;

    @Column(name = "USER_ID")
    private Long userId;

    @Lob
    @Column(name = "REQUEST_MESSAGE", columnDefinition = "CLOB")
    private String requestMessage;

    @Column(name = "REQUEST_TO_LLM_TIMESTAMP")
    private LocalDateTime requestToLLMTimestamp;

    @Lob
    @Column(name = "RESPONSE_FROM_LLM", columnDefinition = "CLOB")
    private String responseFromLLM;

    @Column(name = "RESPONSE_FROM_LLM_TIMESTAMP")
    private LocalDateTime responseFromLLMTimestamp;

    @Column(name = "SQL_EXECUTED")
    private String sqlExecuted;

    @Column(name = "SQL_EXECUTION_TIMESTAMP")
    private LocalDateTime sqlExecutionTimestamp;

    @Column(name = "SQL_RESPONSE_TIMESTAMP")
    private LocalDateTime sqlResponseTimestamp;

    @Lob
    @Column(name = "RESPONSE_MESSAGE", columnDefinition = "CLOB")
    private String responseMessage;


    @Column(name = "RESPONSE_TIMESTAMP")
    private LocalDateTime responseTimestamp;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "GROUP_ID")
    private ChatGroup chatGroup;

    @Lob
    @Column(name = "FINAL_REQUEST_B4_LLM", columnDefinition = "CLOB")
    private String finalSparql;

    @Column(name = "ACTIVE_CONFIG_VERSION")
    private Long activeConfigVersion;

    @Column(name = "USER_DOMAIN_MAP_ID")
    private Long userDomainMapId;

    @Column(name = "BACKEND_SERVICE_NAME", length = 100)
    private String backendServiceName;

}