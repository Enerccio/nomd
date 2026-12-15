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
     * @param photoName the file name of a photo to add, {@code null} for none
     * @param photo     the bytes of a photo added to the piece's photos (its main one when it has none), {@code null}
     *                  to add none
     */
    Cookware savePiece(Cookware piece, String photoName, byte[] photo) throws Exception;

    /** Takes a photo off the piece (its uuid); the next one becomes the main one. A uuid it doesn't have is ignored. */
    Cookware removePhoto(Cookware piece, String photo) throws Exception;

    /** The piece's photos, the main one first; those that are gone are left out. */
    List<Resource> photos(Cookware piece) throws Exception;

    /**
     * A new piece from what was read off a scale or said: the empty weight is the one without the lid, the lid's is
     * given or the difference of the weight with the lid on.
     */
    Cookware fromWeights(String name, Double withoutLid, Double withLid, Double lid);

    /** The piece's photo, {@code null} when it has none (or it is gone). */
    Resource photo(Cookware piece) throws Exception;
}
