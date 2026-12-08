package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.SupplementStack;
import com.github.enerccio.nomd.domain.repository.SupplementStackRepository;
import com.github.enerccio.nomd.domain.service.TrackingStartService;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.SupplementStackService;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class SupplementStackServiceImpl extends ExtendableServiceImpl<SupplementStack, SupplementStackRepository>
        implements SupplementStackService {

    @Autowired
    private TrackingStartService trackingStart;

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryEntryService;

    @Autowired
    private DiaryDayService diaryDayService;

    @Override
    @CommonTxReadOnly
    public List<SupplementStack> findStacks() throws Exception {
        List<SupplementStack> stacks = new ArrayList<>();
        for (SupplementStack stack : findAllForUser()) {
            if (!stack.isDeleted()) {
                stacks.add(stack);
            }
        }
        stacks.sort(Comparator.comparing((SupplementStack s) -> s.getPosition() == null ? Integer.MAX_VALUE
                : s.getPosition()).thenComparing(s -> s.getName() == null ? "" : s.getName()));
        return stacks;
    }

    @Override
    @CommonTxReadOnly
    public List<Item> items(SupplementStack stack) throws Exception {
        List<Item> items = new ArrayList<>();
        for (SupplementStack.Item item : stack.getItems()) {
            Food food = item.food() == null ? null : foodService.findVisible(item.food());
            // a database's food the user has their own version of is that version
            Food version = foodService.versionOf(food);
            if (version != null) {
                food = version;
            }
            items.add(new Item(food == null || food.isDeleted() ? null : food,
                    item.amount() == null ? 0 : item.amount(), item.portion()));
        }
        return items;
    }

    @Override
    @CommonTx
    public SupplementStack saveStack(SupplementStack stack, List<Item> items) throws Exception {
        if (stack.getName() == null || stack.getName().isBlank()) {
            throw new IllegalArgumentException("A stack needs a name");
        }
        List<SupplementStack.Item> stored = new ArrayList<>();
        for (Item item : items) {
            if (item.food() == null || !(item.amount() > 0)) {
                continue;
            }
            // a database food is kept in the main database once used
            Long id = item.food().getId() != null ? item.food().getId() : foodService.cache(item.food()).getId();
            stored.add(new SupplementStack.Item(id, item.amount(), item.portion()));
        }
        stack.setItems(stored);
        if (stack.getPosition() == null) {
            stack.setPosition(findStacks().stream().map(SupplementStack::getPosition).filter(Objects::nonNull)
                    .max(Integer::compare).orElse(-1) + 1);
        }
        return save(stack);
    }

    @Override
    @CommonTxReadOnly
    public List<SupplementStack> plannedOn(LocalDate day) throws Exception {
        return findStacks().stream().filter(stack -> stack.isPlannedOn(day)).toList();
    }

    @Override
    @CommonTx
    public int replaceFood(Food from, Food to) throws Exception {
        int count = 0;
        for (SupplementStack stack : findStacks()) {
            boolean changed = false;
            List<SupplementStack.Item> items = new ArrayList<>();
            for (SupplementStack.Item item : stack.getItems()) {
                if (from.getId().equals(item.food())) {
                    items.add(new SupplementStack.Item(to.getId(), item.amount(), item.portion()));
                    changed = true;
                    count++;
                } else {
                    items.add(item);
                }
            }
            if (changed) {
                stack.setItems(items);
                save(stack);
            }
        }
        return count;
    }

    @Override
    @CommonTx
    public List<DiaryEntry> take(SupplementStack stack, LocalDate day) throws Exception {
        trackingStart.checkOpen(day);
        List<DiaryEntry> taken = entries(stack, day);
        if (!taken.isEmpty()) {
            return taken;
        }
        for (Item item : items(stack)) {
            if (item.food() == null || !(item.amount() > 0)) {
                continue;
            }
            DiaryEntry entry = diaryEntryService.add(day, item.food(), item.amount(), item.portion(), null,
                    stack.getTime(), MatchMethod.STACK);
            entry.setStack(stack.getId());
            taken.add(diaryEntryService.save(entry));
        }
        diaryDayService.setStackSkipped(day, stack.getId(), false);
        return taken;
    }

    @Override
    @CommonTx
    public void untake(SupplementStack stack, LocalDate day) throws Exception {
        diaryEntryService.remove(entries(stack, day));
        diaryDayService.setStackSkipped(day, stack.getId(), true);
    }

    @Override
    @CommonTx
    public int logAutomatic(LocalDate day, LocalDate today) throws Exception {
        if (day.isAfter(today) || trackingStart.isHidden(day) || diaryEntryService.isCompleted(day)) {
            return 0;
        }
        Set<Long> skipped = diaryDayService.findSkippedStacks(day);
        List<DiaryEntry> logged = diaryEntryService.findDay(day);
        int count = 0;
        for (SupplementStack stack : plannedOn(day)) {
            if (!stack.isAutoLog() || skipped.contains(stack.getId()) || before(day, stack)
                    || logged.stream().anyMatch(entry -> stack.getId().equals(entry.getStack()))) {
                continue;
            }
            take(stack, day);
            count++;
        }
        return count;
    }

    /** Whether the day comes before a stack without a start date was created: old days are not filled in. */
    private static boolean before(LocalDate day, SupplementStack stack) {
        if (stack.getActiveFrom() != null || stack.getCreation() == null) {
            return false;
        }
        return day.isBefore(stack.getCreation().toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate());
    }

    /** The stack's entries of the day. */
    private List<DiaryEntry> entries(SupplementStack stack, LocalDate day) throws Exception {
        List<DiaryEntry> entries = new ArrayList<>();
        for (DiaryEntry entry : diaryEntryService.findDay(day)) {
            if (stack.getId().equals(entry.getStack())) {
                entries.add(entry);
            }
        }
        return entries;
    }
}
