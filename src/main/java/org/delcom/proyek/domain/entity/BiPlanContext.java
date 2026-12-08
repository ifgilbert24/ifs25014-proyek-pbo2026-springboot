package org.delcom.proyek.domain.entity;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Safe planning context sent to {@link org.delcom.proyek.domain.repository.IBiPlannerService}.
 * Never includes userId, transaction descriptions, or monetary amounts.
 */
public record BiPlanContext(
        String question,
        LocalDate today,
        ZoneId zoneId,
        List<String> availableCategories,
        List<BiConversationTurn> conversationHistory
) {

    public BiPlanContext {
        availableCategories = availableCategories == null ? List.of() : List.copyOf(availableCategories);
        conversationHistory = conversationHistory == null ? List.of() : List.copyOf(conversationHistory);
    }
}
