package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.repository.StockItemRepository;
import com.github.enerccio.nomd.domain.repository.StockPlaceRepository;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.loc.NM_L;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

public class StockPlaceServiceImpl extends ExtendableServiceImpl<StockPlace, StockPlaceRepository>
        implements StockPlaceService {

    private static final int MAX_NAME = 80;

    @Autowired
    private StockItemRepository itemRepository;

    @Autowired
    private Localization loc;

    /** One user's first look at a time: two at once would make two waiting places. */
    private final Object[] locks = new Object[16];

    {
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new Object();
        }
    }

    @Override
    @CommonTx
    public List<StockPlace> places() throws Exception {
        List<StockPlace> places = getRepository().findPlaces(currentUser);
        if (places.stream().anyMatch(StockPlace::isWaiting)) {
            return places;
        }
        synchronized (locks[(int) (currentUser.getId() % locks.length)]) {
            places = getRepository().findPlaces(currentUser);
            if (places.stream().anyMatch(StockPlace::isWaiting)) {
                return places;
            }
            StockPlace waiting = new StockPlace();
            waiting.setWaiting(true);
            save(waiting);
            if (places.isEmpty()) {
                create(loc.getValue(NM_L.ENUM_STORAGE_PLACE_FRIDGE), StoragePlace.FRIDGE, 1);
                create(loc.getValue(NM_L.ENUM_STORAGE_PLACE_FREEZER), StoragePlace.FREEZER, 2);
                create(loc.getValue(NM_L.LABEL_PANTRY), StoragePlace.ROOM, 3);
            }
            return getRepository().findPlaces(currentUser);
        }
    }

    private StockPlace create(String name, StoragePlace kind, int position) throws Exception {
        StockPlace place = new StockPlace();
        place.setName(name);
        place.setKind(kind);
        place.setPosition(position);
        return save(place);
    }

    @Override
    @CommonTx
    public StockPlace waiting() throws Exception {
        return places().stream().filter(StockPlace::isWaiting).findFirst().orElseThrow();
    }

    @Override
    @CommonTx
    public StockPlace place(String uuid) throws Exception {
        for (StockPlace place : places()) {
            if (place.getUuid().equals(uuid)) {
                return place;
            }
        }
        throw new IllegalArgumentException("No place " + uuid);
    }

    @Override
    @CommonTx
    public StockPlace add(String name, StoragePlace kind) throws Exception {
        int last = places().stream().mapToInt(StockPlace::getPosition).max().orElse(0);
        return create(checked(name), kind == null ? StoragePlace.ROOM : kind, last + 1);
    }

    private static String checked(String name) {
        String text = name == null ? "" : name.strip();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("The place needs a name");
        }
        return text.length() > MAX_NAME ? text.substring(0, MAX_NAME) : text;
    }

    @Override
    @CommonTx
    public StockPlace change(StockPlace place, String name, StoragePlace kind) throws Exception {
        StockPlace current = own(place);
        if (name != null) {
            current.setName(checked(name));
        }
        if (kind != null) {
            current.setKind(kind);
        }
        return save(current);
    }

    /** The user's place as stored, not the waiting one. */
    private StockPlace own(StockPlace place) throws Exception {
        StockPlace current = place(place == null ? null : place.getUuid());
        if (current.isWaiting()) {
            throw new IllegalArgumentException("The place where bought food waits is not changed");
        }
        return current;
    }

    @Override
    @CommonTx
    public List<StockPlace> arrange(List<StockPlace> order) throws Exception {
        List<StockPlace> places = new ArrayList<>(places());
        List<StockPlace> sorted = new ArrayList<>();
        for (StockPlace wanted : order) {
            places.stream().filter(p -> !p.isWaiting() && p.getId().equals(wanted.getId())).findFirst()
                    .filter(p -> !sorted.contains(p)).ifPresent(sorted::add);
        }
        places.stream().filter(p -> !p.isWaiting() && !sorted.contains(p)).toList().forEach(sorted::add);
        for (int i = 0; i < sorted.size(); i++) {
            StockPlace place = sorted.get(i);
            if (place.getPosition() != i + 1) {
                place.setPosition(i + 1);
                save(place);
            }
        }
        return getRepository().findPlaces(currentUser);
    }

    @Override
    @CommonTx
    public void remove(StockPlace place) throws Exception {
        StockPlace current = own(place);
        StockPlace waiting = waiting();
        for (StockItem item : itemRepository.findOpen(currentUser)) {
            if (item.getPlace() != null && item.getPlace().getId().equals(current.getId())) {
                item.setPlace(waiting);
                itemRepository.save(item);
            }
        }
        super.delete(current, false);
    }

    @Override
    @CommonTx
    public StockPlace delete(StockPlace place, boolean hard) throws Exception {
        if (place.isWaiting()) {
            throw new IllegalArgumentException("The place where bought food waits is not removed");
        }
        return super.delete(place, hard);
    }
}
