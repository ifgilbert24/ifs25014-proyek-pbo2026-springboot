package org.delcom.proyek.domain.repository;

import org.delcom.proyek.domain.entity.BiPlanContext;
import org.delcom.proyek.domain.entity.BiPlanResponse;
import org.delcom.proyek.domain.exception.DomainException;

/**
 * Port for translating a natural-language financial question into a structured {@link org.delcom.proyek.domain.entity.QueryPlan}.
 */
public interface IBiPlannerService {

    BiPlanResponse planQuestion(BiPlanContext context) throws DomainException;
}
