package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.collections.StockLinkKind;
import com.github.enerccio.nomd.domain.model.ShopTexts;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockLink;
import com.github.enerccio.nomd.domain.repository.StockLinkRepository;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.Hibernate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StockLinkServiceImpl extends ExtendableServiceImpl<StockLink, StockLinkRepository> implements StockLinkService {

    @Override
    @CommonTxReadOnly
    public StockLink remembered(String shop, String printed) throws Exception {
        String text = ShopTexts.text(printed);
        if (text.isEmpty()) {
            return null;
        }
        StockLink similar = null;
        for (StockLink link : getRepository().findByShop(currentUser, StockLinkKind.RECEIPT, ShopTexts.shop(shop))) {
            if (link.getText().equals(text)) {
                return loaded(link);
            }
            if (similar == null && ShopTexts.similar(link.getText(), text)) {
                similar = link;
            }
        }
        return similar == null ? null : loaded(similar);
    }

    private static StockLink loaded(StockLink link) {
        link.setFood((Food) Hibernate.unproxy(link.getFood()));
        return link;
    }

    @Override
    @CommonTx
    public void learn(String shop, String printed, Food food, Double size) throws Exception {
        String text = ShopTexts.text(printed);
        if (text.isEmpty() || food == null || food.getId() == null) {
            return;
        }
        StockLink link = null;
        for (StockLink known : getRepository().findByShop(currentUser, StockLinkKind.RECEIPT, ShopTexts.shop(shop))) {
            if (known.getText().equals(text)) {
                link = known;
                break;
            }
        }
        boolean same = link != null && link.getFood().getId().equals(food.getId());
        if (link == null) {
            link = new StockLink();
            link.setKind(StockLinkKind.RECEIPT);
            link.setShop(ShopTexts.shop(shop));
            link.setText(text);
        }
        link.setFood(food);
        link.setSize(size != null ? size : same ? link.getSize() : null);
        link.setShopName(StringUtils.isBlank(shop) ? null : StringUtils.abbreviate(shop.strip(), ShopTexts.MAX_SHOP));
        link.setPrinted(StringUtils.abbreviate(printed.strip(), ShopTexts.MAX_TEXT));
        save(link);
    }

    private static String same(Food food) {
        return food.getBasedOn() != null ? food.getBasedOn() : food.getUuid();
    }

    @Override
    @CommonTxReadOnly
    public Map<String, List<Food>> standIns() throws Exception {
        Map<String, List<Food>> foods = new HashMap<>();
        // the latest changed first
        for (StockLink link : getRepository().findByShop(currentUser, StockLinkKind.STANDS_FOR, "")) {
            Food food = loaded(link).getFood();
            if (!food.isDeleted()) {
                foods.computeIfAbsent(link.getText(), key -> new ArrayList<>()).add(food);
            }
        }
        return foods;
    }

    @Override
    @CommonTx
    public void standFor(Food named, Food atHome) throws Exception {
        if (named == null || named.getUuid() == null || atHome == null || atHome.getId() == null
                || same(named).equals(same(atHome))) {
            throw new IllegalArgumentException("A food stands for another one");
        }
        StockLink link = null;
        for (StockLink known : getRepository().findByShop(currentUser, StockLinkKind.STANDS_FOR, "")) {
            if (known.getText().equals(same(named)) && known.getFood().getId().equals(atHome.getId())) {
                link = known;
            }
        }
        if (link == null) {
            link = new StockLink();
            link.setKind(StockLinkKind.STANDS_FOR);
            link.setText(same(named));
        }
        link.setFood(atHome);
        // what the trash calls it
        link.setPrinted(StringUtils.abbreviate(named.getName(), ShopTexts.MAX_TEXT));
        save(link);
    }

    @Override
    @CommonTxReadOnly
    public List<StockLink> links() throws Exception {
        List<StockLink> links = getRepository().findByKind(currentUser, StockLinkKind.RECEIPT);
        links.forEach(StockLinkServiceImpl::loaded);
        return links;
    }

    @Override
    @CommonTx
    public void forget(String uuid) throws Exception {
        StockLink link = uuid == null ? null : findForUser(uuid);
        if (link == null || link.isDeleted()) {
            throw new IllegalArgumentException("No remembered text " + uuid);
        }
        delete(link, false);
    }
}
