package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.Cooking;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.BatchRepository;
import com.github.enerccio.nomd.domain.repository.CookingRepository;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookwareService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BatchServiceImpl extends ExtendableServiceImpl<Batch, BatchRepository> implements BatchService {

    /** The longest a food keeps: two years (a freezer). */
    static final int MAX_KEEP_DAYS = 730;

    @Autowired
    private FoodService foodService;

    @Autowired
    private CookwareService cookwareService;

    @Autowired
    private DiaryEntryRepository entryRepository;

    @Autowired
    private CookingRepository cookingRepository;

    @Autowired
    private SettingService settingService;

    // the diary saves entries into batches and this logs into the diary
    @Autowired
    @Lazy
    private DiaryEntryService diaryService;

    @Override
    @CommonTxReadOnly
    public List<Batch> findOpen() throws Exception {
        return loaded(getRepository().findOpen(currentUser));
    }

    @Override
    @CommonTxReadOnly
    public List<Batch> findByRecipe(Food recipe) throws Exception {
        List<Batch> batches = new ArrayList<>();
        if (recipe == null || recipe.getId() == null) {
            return batches;
        }
        for (Batch batch : getRepository().findByRecipe(recipe)) {
            if (batch.getOwner() != null && batch.getOwner().getId().equals(currentUser.getId())) {
                batches.add(loaded(batch));
            }
        }
        return batches;
    }

    @Override
    @CommonTxReadOnly
    public Batch storage(Food recipe) throws Exception {
        Batch open = null;
        for (Batch batch : findByRecipe(recipe)) {
            if (batch.getStatus() == BatchStatus.OPEN) {
                open = batch;
            }
        }
        return open;
    }

    @Override
    @CommonTx
    public Batch store(Food recipe, LocalDate madeOn) throws Exception {
        Food current = recipe == null || recipe.getId() == null ? null : foodService.find(recipe.getId());
        if (current == null || !current.isRecipe() || current.isShared() || current.isDeleted()
                || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Only the user's own recipes are stored");
        }
        Batch open = storage(current);
        if (open != null) {
            return open;
        }
        Batch batch = new Batch();
        batch.setRecipe(current);
        batch.setPlace(StoragePlace.FRIDGE);
        batch.setCookedOn(madeOn == null ? today() : madeOn);
        Double weight = current.getFinalWeight();
        if (weight != null) {
            double eaten = 0;
            for (DiaryEntry entry : entryRepository.findByFood(currentUser, current)) {
                if (!entry.isPlanned() && entry.getGrams() != null) {
                    eaten += entry.getGrams();
                }
            }
            batch.setRemaining(Math.max(0, weight - eaten));
        }
        batch.setWeighedAfter(getRepository().lastEntryId());
        return loaded(save(batch));
    }

    @Override
    @CommonTx
    public Batch storeCooked(Cooking cooking, Food recipe, Double weight) throws Exception {
        Batch open = storage(recipe);
        Double left = open == null ? null : remaining(open);
        boolean empty = left != null && left < 1;
        if (open != null && (empty || open.isExpired(cooking.getDay()))) {
            close(open, empty ? BatchStatus.FINISHED : BatchStatus.DISCARDED, cooking.getDay());
            cooking.setClosedBatch(open.getUuid());
            open = null;
        }
        if (open == null) {
            open = new Batch();
            open.setRecipe(foodService.find(recipe.getId()));
            open.setPlace(StoragePlace.FRIDGE);
            open.setCookedOn(cooking.getDay());
            open.setFromCooking(true);
            // the cooking's own weight counts on top
            open.setRemaining(weight == null ? null : 0.0);
            open.setWeighedAfter(getRepository().lastEntryId());
            open.setWeighedAfterCooking(cooking.getId() - 1);
            open = save(open);
            for (DiaryEntry entry : entryRepository.findByFood(currentUser, recipe)) {
                if (cooking.getDay().equals(entry.getDay()) && !entry.isPlanned()
                        && (entry.getBatch() == null || entry.getBatch().isDeleted())) {
                    entry.setBatch(open);
                    entryRepository.save(entry);
                    open.setWeighedAfter(Math.min(open.getWeighedAfter(), entry.getId() - 1));
                }
            }
            open = save(open);
        }
        cooking.setBatch(open);
        cooking.setStored(weight);
        return loaded(open);
    }

    @Override
    @CommonTx
    public void takeBack(Cooking cooking) throws Exception {
        Batch batch = cooking.getBatch() == null ? null : find(cooking.getBatch().getId());
        if (batch != null && !batch.isDeleted() && batch.getStatus() == BatchStatus.OPEN
                && cookingRepository.findByBatch(currentUser, batch).isEmpty() && batch.isFromCooking()) {
            delete(batch, false);
        }
        Batch closed = cooking.getClosedBatch() == null ? null : findForUser(cooking.getClosedBatch());
        if (closed != null && !closed.isDeleted() && closed.getStatus() != BatchStatus.OPEN
                && storage(closed.getRecipe()) == null) {
            closed.setStatus(BatchStatus.OPEN);
            closed.setClosedOn(null);
            save(closed);
        }
    }

    @Override
    @CommonTx
    public Batch change(Batch batch, Cookware container, StoragePlace place, LocalDate madeOn, Integer keepForDays)
            throws Exception {
        Batch current = open(batch);
        current.setCookware(own(container));
        if (place != null) {
            current.setPlace(place);
        }
        if (madeOn != null) {
            current.setCookedOn(madeOn);
        }
        if (keepForDays != null && (keepForDays < 0 || keepForDays > MAX_KEEP_DAYS)) {
            throw new IllegalArgumentException("Keeps for 0 to " + MAX_KEEP_DAYS + " days");
        }
        if (!java.util.Objects.equals(keepForDays, current.getKeepForDays())) {
            // the model's reasoning was for its own number
            current.setKeepForNote(null);
        }
        current.setKeepForDays(keepForDays);
        return loaded(save(current));
    }

    @Override
    @CommonTx
    public Batch keepFor(Batch batch, int days, StoragePlace place, String note) throws Exception {
        if (days < 0 || days > MAX_KEEP_DAYS) {
            throw new IllegalArgumentException("Keeps for 0 to " + MAX_KEEP_DAYS + " days");
        }
        Batch current = open(batch);
        current.setKeepForDays(days);
        if (place != null) {
            current.setPlace(place);
        }
        current.setKeepForNote(note == null || note.isBlank() ? null : note.strip());
        return loaded(save(current));
    }

    @Override
    @CommonTxReadOnly
    public Double remaining(Batch batch) throws Exception {
        Batch current = find(batch);
        if (current.getRemaining() == null) {
            return null;
        }
        long after = current.getWeighedAfter() == null ? Long.MIN_VALUE : current.getWeighedAfter();
        double taken = 0;
        for (DiaryEntry entry : entryRepository.findByFood(current.getOwner(), current.getRecipe())) {
            if (entry.getBatch() != null && current.getId().equals(entry.getBatch().getId()) && entry.getId() > after
                    && !entry.isPlanned() && entry.getGrams() != null) {
                taken += entry.getGrams();
            }
        }
        for (Cooking cooking : cookingRepository.findAfter(current.getOwner(), current.getWeighedAfterCooking() == null
                ? Long.MIN_VALUE : current.getWeighedAfterCooking())) {
            if (cooking.getBatch() != null && current.getId().equals(cooking.getBatch().getId())
                    && cooking.getStored() != null) {
                taken -= cooking.getStored();
            }
            for (Cooking.Leftover leftover : cooking.getLeftovers()) {
                taken += current.getUuid().equals(leftover.batch()) ? leftover.grams() : 0;
            }
        }
        return Math.max(0, current.getRemaining() - taken);
    }

    @Override
    public double net(Batch batch, double scale, boolean withLid) {
        Cookware container = batch.getCookware();
        return container == null ? Math.max(0, scale) : container.netWeight(scale, withLid);
    }

    @Override
    @CommonTx
    public Batch weigh(Batch batch, double scale, boolean withLid, Cookware moveTo) throws Exception {
        if (scale < 0) {
            throw new IllegalArgumentException("The scale shows a weight");
        }
        Batch current = open(batch);
        if (moveTo != null) {
            current.setCookware(own(moveTo));
        }
        current.setRemaining(net(current, scale, withLid));
        current.setWeighedAfter(getRepository().lastEntryId());
        current.setWeighedAfterCooking(cookingRepository.lastId());
        return loaded(save(current));
    }

    @Override
    @CommonTx
    public DiaryEntry logRemaining(LocalDate day, Batch batch, double scale, boolean withLid, String mealGroup,
                                   String time) throws Exception {
        Batch current = open(batch);
        Double before = remaining(current);
        if (before == null) {
            throw new IllegalArgumentException("How much was left is not known: weigh it first");
        }
        double left = net(current, scale, withLid);
        double eaten = before - left;
        if (eaten <= 0) {
            throw new IllegalArgumentException("There is not less left than before");
        }
        DiaryEntry entry = diaryService.add(day, current.getRecipe(), Math.round(eaten * 10) / 10.0, null, mealGroup,
                time, MatchMethod.MANUAL, false);
        current.setRemaining(left);
        current.setWeighedAfter(getRepository().lastEntryId());
        current.setWeighedAfterCooking(cookingRepository.lastId());
        save(current);
        return entry;
    }

    @Override
    @CommonTx
    public Batch close(Batch batch, BatchStatus status, LocalDate day) throws Exception {
        if (status == BatchStatus.OPEN) {
            throw new IllegalArgumentException("A batch is closed as finished or discarded");
        }
        Batch current = find(batch);
        current.setStatus(status);
        current.setClosedOn(day == null ? today() : day);
        return loaded(save(current));
    }

    @Override
    @CommonTxReadOnly
    public boolean isExpired(Batch batch) throws Exception {
        return batch != null && batch.isExpired(today());
    }

    @Override
    @CommonTxReadOnly
    public Set<Long> hiddenRecipes() throws Exception {
        LocalDate today = today();
        Set<Long> hidden = new HashSet<>();
        for (Map.Entry<Long, Batch> entry : lastBatches().entrySet()) {
            Batch batch = entry.getValue();
            if (batch.isExpired(today) || batch.getStatus() != BatchStatus.OPEN) {
                hidden.add(entry.getKey());
            }
        }
        return hidden;
    }

    @Override
    @CommonTxReadOnly
    public Set<Long> eatenUpRecipes() throws Exception {
        Set<Long> eaten = new HashSet<>();
        for (Map.Entry<Long, Batch> entry : lastBatches().entrySet()) {
            if (entry.getValue().getStatus() == BatchStatus.FINISHED) {
                eaten.add(entry.getKey());
            }
        }
        return eaten;
    }

    /** Each recipe's last batch, by the recipe's id: it decides whether the recipe is stored. */
    private Map<Long, Batch> lastBatches() throws Exception {
        Map<Long, Batch> last = new HashMap<>();
        for (Batch batch : getRepository().findAll(currentUser)) {
            last.merge(batch.getRecipe().getId(), batch, (a, b) -> b.getId() > a.getId() ? b : a);
        }
        return last;
    }

    /** The batch with its recipe and container loaded, to be read outside the transaction. */
    private static Batch loaded(Batch batch) {
        if (batch != null) {
            Hibernate.initialize(batch.getRecipe());
            Hibernate.initialize(batch.getCookware());
        }
        return batch;
    }

    private static List<Batch> loaded(List<Batch> batches) {
        batches.forEach(BatchServiceImpl::loaded);
        return batches;
    }

    /** The user's batch as stored, still open. */
    private Batch open(Batch batch) throws Exception {
        Batch current = find(batch);
        if (current == null || current.getOwner() == null || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a batch of the user");
        }
        if (current.getStatus() != BatchStatus.OPEN) {
            throw new IllegalArgumentException("The batch is closed");
        }
        return current;
    }

    /** The user's piece of cookware, {@code null} for none. */
    private Cookware own(Cookware piece) throws Exception {
        if (piece == null) {
            return null;
        }
        Cookware current = cookwareService.find(piece);
        if (current == null || current.getOwner() == null || !current.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a piece of the user's cookware");
        }
        return current;
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, Boolean> eatenUp(java.util.Collection<Food> recipes) throws Exception {
        Map<Long, Boolean> eaten = new HashMap<>();
        for (Food recipe : recipes) {
            Batch last = last(recipe);
            if (last != null) {
                eaten.put(recipe.getId(), last.getStatus() == BatchStatus.FINISHED);
            }
        }
        return eaten;
    }

    /** The recipe's newest storage, null for none. */
    private Batch last(Food recipe) throws Exception {
        Batch last = null;
        for (Batch batch : findByRecipe(recipe)) {
            if (last == null || batch.getId() > last.getId()) {
                last = batch;
            }
        }
        return last;
    }

    @Override
    @CommonTx
    public int setEatenUp(java.util.Collection<Food> recipes, boolean eaten) throws Exception {
        LocalDate today = today();
        int changed = 0;
        for (Food recipe : recipes) {
            Food current = recipe == null || recipe.getId() == null ? null : foodService.find(recipe.getId());
            if (current == null || !current.isRecipe() || current.isShared() || current.isDeleted()
                    || !current.getOwner().getId().equals(currentUser.getId())) {
                continue;
            }
            Batch last = last(current);
            if (eaten) {
                if (last != null && last.getStatus() == BatchStatus.FINISHED) {
                    continue;
                }
                if (last == null) {
                    LocalDate made = current.getCookedOn() != null ? current.getCookedOn()
                            : current.getCreation() == null ? today
                            : current.getCreation().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
                    last = store(current, made.isAfter(today) ? today : made);
                    last.setOnlyMarked(true);
                    last = save(last);
                }
                close(last, BatchStatus.FINISHED, last.getClosedOn() != null ? last.getClosedOn() : today);
                changed++;
            } else if (last != null && last.getStatus() == BatchStatus.FINISHED) {
                Batch reopened = find(last);
                changed++;
                if (reopened.isOnlyMarked()) {
                    delete(reopened, true);
                    continue;
                }
                reopened.setStatus(BatchStatus.OPEN);
                reopened.setClosedOn(null);
                save(reopened);
            }
        }
        return changed;
    }

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }
}
