package com.github.enerccio.nomd.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.repository.CookwareRepository;

public class JpaCookwareRepository extends JpaExtendableRepository<Cookware> implements CookwareRepository {

    @Override
    protected Class<Cookware> getEntityClass() {
        return Cookware.class;
    }
}
