package com.pdfchat.service;

import com.pdfchat.entity.Document;
import com.pdfchat.event.DocumentUploadEvent;
import com.pdfchat.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentRecoveryRunner implements ApplicationRunner {

    private final DocumentRepository documentRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public void run(ApplicationArguments args) {
        List<Document> pendingDocs = documentRepository.findByStatus("PROCESSING");
        if (!pendingDocs.isEmpty()) {
            log.info("Discovered {} pending/interrupted document(s) in PROCESSING status. Initiating durable recovery...",
                    pendingDocs.size());
            for (Document doc : pendingDocs) {
                log.info("Triggering recovery for interrupted document id={} ('{}')",
                        doc.getId(), doc.getOriginalFilename());
                eventPublisher.publishEvent(new DocumentUploadEvent(doc.getId()));
            }
        } else {
            log.info("Document recovery check complete: 0 interrupted documents found in PROCESSING status.");
        }
    }
}
