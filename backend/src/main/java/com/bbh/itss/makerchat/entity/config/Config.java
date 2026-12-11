package com.bbh.itss.makerchat.entity.config;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;


@Entity
@Table(name = "DIM_CONFIGURATION_LIST")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class Config {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LIST_ID", nullable = false)
    private Long listId;

    @Column(name = "DOMAIN_ID")
    private Long domainId;

    @Column(name = "CONFIG_VERSION")
    private Long configVersion;

    @Lob
    @Column(name = "RDF_FILE", columnDefinition = "CLOB")
    private String rdfFile;

    @Lob
    @Column(name = "MAPPING_FILE", columnDefinition = "CLOB")
    private String mappingFile;

    @Lob
    @Column(name = "JSON_TERM_FILE", columnDefinition = "CLOB")
    private String jsonTermFile;

    @Lob
    @Column(name = "SYSTEM_PROMPT_TEMPLATE", columnDefinition = "CLOB")
    private String systemPromptTemplate;

    @CreationTimestamp
    @Column(name = "CREATED_TIMESTAMP")
    private LocalDateTime createdTimestamp;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @UpdateTimestamp
    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;

    @Column(name = "UPDATED_BY")
    private String updatedBy;


}