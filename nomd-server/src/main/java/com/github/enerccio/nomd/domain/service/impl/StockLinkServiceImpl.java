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

import java.util.List;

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
