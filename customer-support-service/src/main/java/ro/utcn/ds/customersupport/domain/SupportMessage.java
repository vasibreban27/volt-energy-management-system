package ro.utcn.ds.customersupport.domain;

import java.time.Instant;
import java.util.UUID;

public record SupportMessage(UUID id, UUID userId, String question, String answer,
                             String source, String status, Instant createdAt, Instant answeredAt) {}
