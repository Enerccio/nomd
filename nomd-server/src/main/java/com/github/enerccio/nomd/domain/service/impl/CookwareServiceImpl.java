package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.nomd.domain.model.impl.Cookware;
import com.github.enerccio.nomd.domain.repository.CookwareRepository;
import com.github.enerccio.nomd.domain.service.CookwareService;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;

public class CookwareServiceImpl extends ExtendableServiceImpl<Cookware, CookwareRepository> implements CookwareService {

    @Autowired
    private ResourceService resourceService;

    @Override
    @CommonTxReadOnly
    public List<Cookware> findPieces() throws Exception {
        Collator collator = Collator.getInstance();
        return findAllForUser().stream().filter(piece -> !piece.isDeleted())
                .sorted(Comparator.comparing(Cookware::getName, collator)).toList();
    }

    @Override
    @CommonTx
    public Cookware savePiece(Cookware piece, String photoName, byte[] photo) throws Exception {
        if (piece.getName() == null || piece.getName().isBlank()) {
            throw new IllegalArgumentException("A piece of cookware needs a name");
        }
        if (piece.getEmptyWeight() != null && piece.getEmptyWeight() < 0
                || piece.getLidWeight() != null && piece.getLidWeight() < 0) {
            throw new IllegalArgumentException("A weight cannot be negative");
        }
        piece.setName(piece.getName().strip());
        Resource image = photo == null ? null : resourceService.uploadImage(photoName, photo);
        if (image != null) {
            List<String> photos = piece.getPhotos();
            photos.add(image.getUuid());
            piece.setPhotos(photos);
        }
        Cookware saved = save(piece);
        if (image != null) {
            resourceService.link(image, Cookware.class, saved.getId());
        }
        return saved;
    }

    @Override
    public Cookware fromWeights(String name, Double withoutLid, Double withLid, Double lid) {
        Cookware piece = new Cookware();
        piece.setName(name);
        piece.setEmptyWeight(positive(withoutLid));
        Double lidWeight = positive(lid);
        if (lidWeight == null && positive(withLid) != null && piece.getEmptyWeight() != null
                && withLid > piece.getEmptyWeight()) {
            lidWeight = withLid - piece.getEmptyWeight();
        }
        if (piece.getEmptyWeight() == null && positive(withLid) != null && lidWeight != null && withLid > lidWeight) {
            piece.setEmptyWeight(withLid - lidWeight);
        }
        piece.setLidWeight(lidWeight);
        return piece;
    }

    private static Double positive(Double value) {
        return value == null || !(value > 0) ? null : value;
    }

    @Override
    @CommonTx
    public Cookware removePhoto(Cookware piece, String photo) throws Exception {
        List<String> photos = piece.getPhotos();
        if (!photos.remove(photo)) {
            return piece;
        }
        piece.setPhotos(photos);
        Cookware saved = save(piece);
        Resource image = resourceService.findImage(photo);
        if (image != null) {
            resourceService.unlink(image);
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Resource> photos(Cookware piece) throws Exception {
        List<Resource> photos = new java.util.ArrayList<>();
        for (String uuid : piece.getPhotos()) {
            Resource image = resourceService.findImage(uuid);
            if (image != null) {
                photos.add(image);
            }
        }
        return photos;
    }

    @Override
    @CommonTxReadOnly
    public Resource photo(Cookware piece) throws Exception {
        return piece.getPhoto() == null ? null : resourceService.findImage(piece.getPhoto());
    }
}
