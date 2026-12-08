package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.NlBiAdminStats;
import org.delcom.proyek.domain.entity.NlQuestionRecord;

import java.util.List;
import java.util.Optional;

/**
 * Port for storing and querying NL-BI question history, feedback ratings, and aggregate admin metrics.
 */
public interface INlQuestionRepository {

    NlQuestionRecord save(NlQuestionRecord record);

    Optional<NlQuestionRecord> findById(int id);

    List<NlQuestionRecord> findByUserId(int userId, int limit);

    boolean updateRating(int id, int userId, int rating, String feedbackComment);

    boolean deleteByIdAndUserId(int id, int userId);

    NlBiAdminStats computeAdminStats();
}
