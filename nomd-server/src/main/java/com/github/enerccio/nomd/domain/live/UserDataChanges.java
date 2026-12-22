package com.github.enerccio.nomd.domain.live;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.vaadin.flow.component.UI;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Tells who listens when a user's data changed, whoever changed it: the phone app or another client through the API, the MCP
 * server, the language model, another browser tab. The entity listener of the entities a page shows (the diary's, the foods,
 * the targets, the user's settings): a change is told once per user and transaction after the commit (at once without a
 * transaction), never when it is rolled back. The page that made the change itself (the {@link UI} of the thread) is not
 * told: it shows its own change already.
 */
public class UserDataChanges {

    private static final Logger log = LoggerFactory.getLogger(UserDataChanges.class);

    private static final Object TRANSACTION_KEY = new Object();

    private record Listener(Object origin, Runnable changed) {
    }

    private static final Map<Long, Set<Listener>> LISTENERS = new ConcurrentHashMap<>();

    /**
     * Listens to the changes of the user's data.
     *
     * @param origin  changes made by this (the page's {@link UI}) are not told
     * @param changed called on the thread that committed the change: it must only hand the news on, quickly
     * @return stops listening
     */
    public static Runnable listen(long userId, Object origin, Runnable changed) {
        Listener listener = new Listener(origin, changed);
        LISTENERS.computeIfAbsent(userId, _ -> new CopyOnWriteArraySet<>()).add(listener);
        return () -> LISTENERS.computeIfPresent(userId, (_, set) -> {
            set.remove(listener);
            return set.isEmpty() ? null : set;
        });
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    public void onChange(Object entity) {
        if (!(entity instanceof OwnedEntity owned)) {
            return;
        }
        User owner = owned.getOwner();
        if (owner == null || owner.getId() == null || !LISTENERS.containsKey(owner.getId())) {
            // shared foods, or nobody of this user has a page open
            return;
        }
        changed(owner.getId(), UI.getCurrent());
    }

    /**
     * Tells of a change of the user's data that no entity of theirs says (another user offered them something).
     *
     * @param origin the page that made it, not told; {@code null} for none
     */
    public static void changed(long userId, Object origin) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            tell(Set.of(userId), origin);
            return;
        }
        @SuppressWarnings("unchecked")
        Set<Long> users = (Set<Long>) TransactionSynchronizationManager.getResource(TRANSACTION_KEY);
        if (users == null) {
            Set<Long> collected = new HashSet<>();
            users = collected;
            TransactionSynchronizationManager.bindResource(TRANSACTION_KEY, collected);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(TRANSACTION_KEY);
                    if (status == STATUS_COMMITTED) {
                        tell(collected, origin);
                    }
                }
            });
        }
        users.add(userId);
    }

    private static void tell(Set<Long> users, Object origin) {
        for (Long userId : users) {
            Set<Listener> listeners = LISTENERS.get(userId);
            if (listeners == null) {
                continue;
            }
            for (Listener listener : listeners) {
                if (origin != null && listener.origin() == origin) {
                    continue;
                }
                try {
                    listener.changed().run();
                } catch (RuntimeException e) {
                    log.warn("A listener of the user's data failed", e);
                }
            }
        }
    }
}
