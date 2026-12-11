package com.bbh.itss.makerchat.service.api.ai_lab;

import com.bbh.itss.makerchat.entity.config.Config;
import com.bbh.itss.makerchat.repository.ConfigRepository;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.service.exception.NoConfigFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AIDomainFileService {

    private final ConfigRepository configRepository;
    private final DomainRegistryRepository  domainRegistryRepository;

    @Value("${api.fund-accounting.domainId}")
    private Long fundAccountingDomainId;

    @Value("${ontology.files.fallbackDir}")
    private String fallbackDir;

    @Value("${ontology.files.aiDomainOntology}")
    private String aiOntologyFilename;


    public String getAiGuideFilename() {
        Optional<Config> config = configRepository.findByDomainIdAndConfigVersion(fundAccountingDomainId, getActiveConfigVersionFromDomainId(fundAccountingDomainId));

        if (config.isPresent()) {
            log.info("Successfully received config from db");
            return config.get().getJsonTermFile();
        } else {
            throw new NoConfigFoundException();
        }
    }

    public Long getActiveConfigVersionFromDomainId(Long domainId) {
        return domainRegistryRepository.findByDomainId(fundAccountingDomainId).getActiveConfigVersion();
    }

//    @PostConstruct
    public void preloadAiGuideFile() {
        try {
            log.info("Downloading AI guide file from AUDIT DB");

            String file = getAiGuideFilename();
            if (file == null) {
                log.warn("No AI guide file found");
                return;
            }

            File targetDir = determineWritableDirectory();
            saveFile(aiOntologyFilename, file, targetDir);

            log.info("AI guide file successfully preloaded.");
        } catch (Exception e) {
            log.error("Failed to preload AI guide file", e);
        }
    }

    private File determineWritableDirectory() {
        String targetDirPath = System.getProperty("user.dir");
        File targetDir = new File(targetDirPath);

        if (!targetDir.canWrite()) {
            log.warn("{} is not writable. Falling back to {}", targetDirPath, fallbackDir);
            targetDir = new File(fallbackDir);
        }

        if (!targetDir.exists() && !targetDir.mkdirs()) {
            log.error("Failed to create target directory: {}", targetDir.getAbsolutePath());
        }

        return targetDir;
    }

    private void saveFile(String fileName, String fileContent, File targetDir) {
        File file = new File(targetDir, fileName);

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(fileContent.getBytes());
            file.setReadable(true, false);
            file.setWritable(true, false);
            log.info("Saved AI guide file locally: {}", file.getAbsolutePath());
        } catch (IOException e) {
            log.error("Failed to save AI guide file: {}", fileName, e);
        }
    }

}