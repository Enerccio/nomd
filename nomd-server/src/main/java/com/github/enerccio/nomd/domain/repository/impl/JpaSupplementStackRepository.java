package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.repository.SupplementStackRepository;

public class JpaSupplementStackRepository extends JpaExtendableRepository<SupplementStack>
        implements SupplementStackRepository {

    @Override
    protected Class<SupplementStack> getEntityClass() {
        return SupplementStack.class;
    }
}
