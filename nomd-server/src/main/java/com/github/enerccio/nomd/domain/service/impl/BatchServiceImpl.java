package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.BatchRepository;
import com.github.enerccio.nomd.domain.service.BatchService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BatchServiceImpl extends ExtendableServiceImpl<Batch, BatchRepository> implements BatchService {

    @Override
    @CommonTxReadOnly
    public List<Batch> findOpen() throws Exception {
        return getRepository().findOpen(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public List<Batch> findByRecipe(Food recipe) throws Exception {
        List<Batch> batches = new ArrayList<>();
        for (Batch batch : getRepository().findByRecipe(recipe)) {
            if (batch.getOwner() != null && batch.getOwner().getId().equals(currentUser.getId())) {
                batches.add(batch);
            }
        }
        return batches;
    }

    @Override
    @CommonTx
    public Batch take(Batch batch, double grams) throws Exception {
        Batch current = find(batch);
        if (current.getRemaining() != null) {
            current.setRemaining(Math.max(0, current.getRemaining() - grams));
        }
        return save(current);
    }

    @Override
    @CommonTx
    public Batch close(Batch batch, BatchStatus status, LocalDate day) throws Exception {
        if (status == BatchStatus.OPEN) {
            throw new IllegalArgumentException("A batch is closed as finished or discarded");
        }
        Batch current = find(batch);
        current.setStatus(status);
        current.setClosedOn(day);
        return save(current);
    }
}
