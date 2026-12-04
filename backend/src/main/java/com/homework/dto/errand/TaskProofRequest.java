package com.homework.dto.errand;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Sets a SIMPLE errand task's linked proof post (a valid, existing post id). */
public record TaskProofRequest(@NotNull(message = "proofId is required") UUID proofId) {
}
