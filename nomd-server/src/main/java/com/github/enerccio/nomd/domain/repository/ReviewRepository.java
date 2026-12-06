package com.github.enerccio.nomd.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.model.impl.Review;

import java.util.List;

public interface ReviewRepository extends ExtendableRepository<Review> {

    /** The user's reviews, the latest period first (the newest first within a period), at most {@code limit}. */
    List<Review> findLatest(User user, int limit) throws Exception;
}
