package com.github.enerccio.nomd.domain.service;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.repository.CookwareRepository;

import java.util.List;

/** The user's cookware: pots, pans, bowls and boxes with their empty weights, which weighing in them takes off. */
public interface CookwareService extends ExtendableService<Cookware, CookwareRepository> {

    /** The user's pieces, by name. */
    List<Cookware> findPieces() throws Exception;

    /**
     * Saves a piece; a name is needed and the weights must not be negative.
     *
     * @param photoName the photo's file name, {@code null} to keep the photo the piece has
     * @param photo     the photo's bytes, {@code null} to keep it
     */
    Cookware savePiece(Cookware piece, String photoName, byte[] photo) throws Exception;

    /**
     * A new piece from what was read off a scale or said: the empty weight is the one without the lid, the lid's is
     * given or the difference of the weight with the lid on.
     */
    Cookware fromWeights(String name, Double withoutLid, Double withLid, Double lid);

    /** The piece's photo, {@code null} when it has none (or it is gone). */
    Resource photo(Cookware piece) throws Exception;
}
