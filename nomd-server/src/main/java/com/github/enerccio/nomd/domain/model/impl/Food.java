package com.github.enerccio.nomd.domain.model.impl;

import com.github.enerccio.nomd.domain.live.UserDataChanges;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.llm.commons.domain.traits.Fulltextable;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.FoodSources;
import com.github.enerccio.nomd.domain.collections.FoodState;
import com.github.enerccio.nomd.domain.collections.Provenance;
import com.github.enerccio.nomd.domain.model.DayKeys;
import com.github.enerccio.nomd.domain.model.JsonLists;
import com.github.enerccio.nomd.domain.model.Portion;
import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A food: a generic food, a product, a recipe (a batch of home cooking) or a supplement. Its nutrient values are
 * {@link FoodNutrient} rows, per 100 g ({@link FoodKind#FOOD}, {@link FoodKind#RECIPE}) or per unit
 * ({@link FoodKind#SUPPLEMENT}). A recipe's values are derived from its {@link RecipeIngredient}s and its cooked weight.
 * <p>
 * A food with an owner is that user's own (a custom food, a recipe, a product copied from an online provider); a food
 * without one is shared by every user of the server (an imported database) and only administrators change it.
 * <p>
 * The evidence behind the values (a label photo, the manufacturer's email, a saved page) is kept as resources linked
 * to the food (the platform's {@code Resource} with this class and id).
 * <p>
 * Columns: what is searched, filtered or looked up ({@code name}, {@code kind}, {@code source} + {@code sourceId},
 * {@code barcodes}); everything else is an extended attribute.
 */
@Entity
@EntityListeners(UserDataChanges.class)
@Table(name = "foods")
public class Food extends ExtendableEntity {

    @Fulltextable
    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FoodKind kind = FoodKind.FOOD;

    /** Where the food comes from: {@code FoodSources} or a provider's code. */
    @Column(nullable = false, length = 32)
    private String source = FoodSources.CUSTOM;

    /** The food's id in its source (a USDA FDC id, a Cronometer food id, a page slug). */
    @Column(length = 128)
    private String sourceId;

    /** The EAN/UPC codes, space-separated with a space on both ends, so {@code LIKE '% code %'} finds one. */
    @Column(length = 512)
    private String barcodes;

    /**
     * The uuid of the shared food this one is the user's own version of (a database's food they edited for
     * themselves); it takes the original's place for its user. {@code null} for any other food.
     */
    @Column(length = 36)
    private String basedOn;

    /**
     * The uuid of another user's food this one was copied from when the user accepted it: a weak link (that food may be
     * gone, and nothing follows its changes), by which an update they send finds the copy. {@code null} for any other.
     */
    @Column(length = 36)
    private String sharedFrom;

    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String brand;

    @ExtendedAttribute
    @Transient
    private String category;

    /** The source's page of the food, when it has one. */
    @ExtendedAttribute
    @Transient
    private String sourceUrl;

    /** The uuid of the food's photo (a resource linked to the food), {@code null} without one. */
    @ExtendedAttribute
    @Transient
    private String photo;

    /**
     * The uuids of the food's other photos (its nutrition label, the ingredients, the back of the package),
     * comma-separated, in the order they were added; resources linked to the food like the main one.
     */
    @ExtendedAttribute
    @Transient
    private String morePhotos;

    /** Grams per millilitre, for liquids logged by volume. */
    @ExtendedAttribute
    @Transient
    private Double density;

    /** Other names, one per line: what the user calls the food, confirmed matches of phrases. */
    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String aliases;

    /**
     * The name translated into other languages, one {@code language<TAB>name} per line: a reference database's food
     * copies them from its file (an administrator's translation of the database). Searched like the name; the name stays
     * the one stored and edited.
     */
    @Fulltextable
    @ExtendedAttribute
    @Transient
    private String translatedNames;

    @ExtendedAttribute
    @Transient
    private FoodState state;

    @ExtendedAttribute
    @Transient
    private Provenance provenance;

    /**
     * The carbohydrates are a European label's (without fiber) and the fiber is unknown, so they are short of the total
     * by it; the fiber is added when it becomes known ({@code domain.label.Carbs}). {@code null} or false: total.
     */
    @ExtendedAttribute
    @Transient
    private Boolean carbsWithoutFiber;

    @ExtendedAttribute
    @Transient
    private String notes;

    /** JSON array of {@link Portion}. */
    @ExtendedAttribute
    @Transient
    private String portions;

    /**
     * The unit the food is offered in first when it is used (the diary, a recipe): a portion's key, {@link #GRAMS}, or
     * {@code null} for the user's default ({@code UserSetting.isPortionsFirst()}); see {@link #offeredPortion}.
     */
    @ExtendedAttribute
    @Transient
    private String defaultPortion;

    /** The amount logged last time, a suggestion only (in {@link #lastPortion} or grams). */
    @ExtendedAttribute
    @Transient
    private Double lastAmount;

    @ExtendedAttribute
    @Transient
    private String lastPortion;

    /** For a supplement: what one unit is called (tablet, capsule, scoop). */
    @ExtendedAttribute
    @Transient
    private String unitName;

    /** For a supplement: what one unit weighs, grams; {@code null} when unknown. */
    @ExtendedAttribute
    @Transient
    private Double unitGrams;

    // --- recipes ---

    /** Sum of the ingredients' grams, set when the recipe is computed. */
    @ExtendedAttribute
    @Transient
    private Double rawWeight;

    /** What the finished dish weighed (without the pot); {@code null} when it was not weighed. */
    @ExtendedAttribute
    @Transient
    private Double cookedWeight;

    @ExtendedAttribute
    @Transient
    private Double servings;

    @ExtendedAttribute
    @Transient
    private String cookedOn;

    /** The uuid of the recipe this batch was copied from ("the same as last time"). */
    @ExtendedAttribute
    @Transient
    private String copiedFrom;

    /** The name of the user who shared the food ({@link #sharedFrom}), as it was then. */
    @ExtendedAttribute
    @Transient
    private String sharedBy;

    // --- deep frying: the oil is the recipe's ingredient marked as frying, its grams what the food took in ---

    /** What the frying oil weighed before frying (without the fryer). */
    @ExtendedAttribute
    @Transient
    private Double fryingBefore;

    /** What the frying oil weighed after frying, with the crumbs fallen into it. */
    @ExtendedAttribute
    @Transient
    private Double fryingAfter;

    /** The crumbs of the food left in the oil, in grams (they weigh on the oil after frying). */
    @ExtendedAttribute
    @Transient
    private Double fryingCrumbs;

    /** The oil lost in frying other than into the food (spattered, smoked), in grams. */
    @ExtendedAttribute
    @Transient
    private Double fryingLoss;

    /** The language model's reasoning of the crumbs and the loss, when it estimated them. */
    @ExtendedAttribute
    @Transient
    private String fryingNote;

    /** Where its database has its photo and, in the same folder, its nutrition table's ({@code ImportedFood}). */
    @ExtendedAttribute
    @Transient
    private String sourcePhoto;

    @ExtendedAttribute
    @Transient
    private String sourceLabelPhoto;

    public String getSourcePhoto() {
        return sourcePhoto;
    }

    public String getSourceLabelPhoto() {
        return sourceLabelPhoto;
    }

    public void setSourcePhotos(String photo, String labelPhoto) {
        this.sourcePhoto = photo;
        this.sourceLabelPhoto = photo == null ? null : labelPhoto;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** The name in the language (its code, {@code cs}): the translated one when there is one, else the name. */
    public String displayName(String language) {
        String translated = language == null ? null : getTranslatedNames().get(language);
        return translated == null || translated.isBlank() ? name : translated;
    }

    /** The translated names, language code → name. */
    public java.util.Map<String, String> getTranslatedNames() {
        java.util.Map<String, String> names = new java.util.TreeMap<>();
        if (translatedNames != null) {
            for (String line : translatedNames.split("\n")) {
                int tab = line.indexOf('\t');
                if (tab > 0 && tab < line.length() - 1) {
                    names.put(line.substring(0, tab), line.substring(tab + 1));
                }
            }
        }
        return names;
    }

    /** Sets the translated names (language code → name); blank ones are left out. */
    public void setTranslatedNames(java.util.Map<String, String> names) {
        StringBuilder text = new StringBuilder();
        if (names != null) {
            new java.util.TreeMap<>(names).forEach((language, translated) -> {
                if (language != null && !language.isBlank() && translated != null && !translated.isBlank()) {
                    text.append(language.strip()).append('\t').append(translated.strip().replace('\n', ' ')).append('\n');
                }
            });
        }
        this.translatedNames = text.isEmpty() ? null : text.toString();
    }

    public FoodKind getKind() {
        return kind;
    }

    public void setKind(FoodKind kind) {
        this.kind = kind;
    }

    public boolean isRecipe() {
        return kind == FoodKind.RECIPE;
    }

    /** Whether the values are per unit (a supplement) rather than per 100 g. */
    public boolean isPerUnit() {
        return kind == FoodKind.SUPPLEMENT;
    }

    /** Whether the food is shared by all users (no owner). */
    public boolean isShared() {
        return getOwner() == null;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSourceId() {
        return sourceId;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    /** The barcodes, never {@code null}. */
    public List<String> getBarcodes() {
        if (barcodes == null || barcodes.isBlank()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(barcodes.trim().split("\\s+")));
    }

    public void setBarcodes(List<String> codes) {
        Set<String> clean = new LinkedHashSet<>();
        if (codes != null) {
            for (String code : codes) {
                String c = normalizeBarcode(code);
                if (c != null) {
                    clean.add(c);
                }
            }
        }
        this.barcodes = clean.isEmpty() ? null : " " + String.join(" ", clean) + " ";
    }

    public void addBarcode(String code) {
        List<String> codes = getBarcodes();
        codes.add(code);
        setBarcodes(codes);
    }

    /** The digits of a barcode, {@code null} when there are none. */
    public static String normalizeBarcode(String code) {
        if (code == null) {
            return null;
        }
        String digits = code.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? null : digits;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public String getPhoto() {
        return photo;
    }

    public void setPhoto(String photo) {
        this.photo = photo;
    }

    public String getMorePhotos() {
        return morePhotos;
    }

    public void setMorePhotos(String morePhotos) {
        this.morePhotos = morePhotos;
    }

    /** The uuids of all the food's photos, the main one first. */
    public List<String> getPhotos() {
        List<String> photos = new ArrayList<>();
        if (photo != null) {
            photos.add(photo);
        }
        if (morePhotos != null) {
            for (String uuid : morePhotos.split(",")) {
                if (!uuid.isBlank()) {
                    photos.add(uuid.strip());
                }
            }
        }
        return photos;
    }

    /** Sets all the photos: the first is the main one. */
    public void setPhotos(List<String> photos) {
        this.photo = photos == null || photos.isEmpty() ? null : photos.getFirst();
        this.morePhotos = photos == null || photos.size() < 2 ? null : String.join(",", photos.subList(1, photos.size()));
    }

    public Double getDensity() {
        return density;
    }

    public void setDensity(Double density) {
        this.density = density;
    }

    /** The aliases, never {@code null}. */
    public List<String> getAliases() {
        List<String> list = new ArrayList<>();
        if (aliases != null) {
            for (String line : aliases.split("\n")) {
                if (!line.isBlank()) {
                    list.add(line.trim());
                }
            }
        }
        return list;
    }

    public void setAliases(List<String> list) {
        Set<String> clean = new LinkedHashSet<>();
        if (list != null) {
            for (String alias : list) {
                if (alias != null && !alias.isBlank()) {
                    clean.add(alias.trim());
                }
            }
        }
        this.aliases = clean.isEmpty() ? null : String.join("\n", clean);
    }

    public FoodState getState() {
        return state == null ? FoodState.AS_SOLD : state;
    }

    public void setState(FoodState state) {
        this.state = state;
    }

    public Provenance getProvenance() {
        return provenance;
    }

    public void setProvenance(Provenance provenance) {
        this.provenance = provenance;
    }

    public boolean isCarbsWithoutFiber() {
        return Boolean.TRUE.equals(carbsWithoutFiber);
    }

    public void setCarbsWithoutFiber(boolean carbsWithoutFiber) {
        this.carbsWithoutFiber = carbsWithoutFiber ? Boolean.TRUE : null;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    /** The portions in the order they are offered, never {@code null}. */
    public List<Portion> getPortions() {
        List<Portion> list = JsonLists.read(portions, Portion.class);
        if (isPerUnit()) {
            // the phone app once kept a supplement's units as servings; a supplement's portions of units weigh what
            // the units do
            list.replaceAll(portion -> (portion.units() == null && portion.servings() != null && portion.servings() > 0
                    ? new Portion(portion.key(), portion.name(), null, null, portion.servings()) : portion)
                    .forUnitGrams(unitGrams));
        }
        return list;
    }

    public void setPortions(List<Portion> list) {
        this.portions = JsonLists.write(list);
    }

    /** The portion of the key, {@code null} for none or an unknown key. */
    public Portion getPortion(String key) {
        if (key == null) {
            return null;
        }
        for (Portion p : getPortions()) {
            if (key.equals(p.key())) {
                return p;
            }
        }
        return null;
    }

    /** The default portion that means grams, whatever the user's default is; never a portion's key. */
    public static final String GRAMS = "@grams";

    /**
     * The portion the food is offered in first: {@code null} for grams.
     *
     * @param portionsFirst the user's default when the food has none: a portion (the first) rather than grams
     */
    public String offeredPortion(boolean portionsFirst) {
        if (GRAMS.equals(defaultPortion)) {
            return null;
        }
        if (getPortion(defaultPortion) != null) {
            return defaultPortion;
        }
        if (!portionsFirst) {
            return null;
        }
        List<Portion> list = getPortions();
        return list.isEmpty() ? null : list.getFirst().key();
    }

    public String getDefaultPortion() {
        return defaultPortion;
    }

    public void setDefaultPortion(String defaultPortion) {
        this.defaultPortion = defaultPortion;
    }

    public Double getLastAmount() {
        return lastAmount;
    }

    public void setLastAmount(Double lastAmount) {
        this.lastAmount = lastAmount;
    }

    public String getLastPortion() {
        return lastPortion;
    }

    public void setLastPortion(String lastPortion) {
        this.lastPortion = lastPortion;
    }

    public String getUnitName() {
        return unitName;
    }

    public Double getUnitGrams() {
        return unitGrams;
    }

    public void setUnitGrams(Double unitGrams) {
        this.unitGrams = unitGrams != null && unitGrams > 0 ? unitGrams : null;
    }

    public void setUnitName(String unitName) {
        this.unitName = unitName;
    }

    public Double getRawWeight() {
        return rawWeight;
    }

    public void setRawWeight(Double rawWeight) {
        this.rawWeight = rawWeight;
    }

    public Double getCookedWeight() {
        return cookedWeight;
    }

    public void setCookedWeight(Double cookedWeight) {
        this.cookedWeight = cookedWeight;
    }

    /** The weight the recipe's values are divided by: the cooked weight, or the raw one when it was not weighed. */
    public Double getFinalWeight() {
        return cookedWeight != null && cookedWeight > 0 ? cookedWeight : rawWeight;
    }

    public Double getServings() {
        return servings;
    }

    public void setServings(Double servings) {
        this.servings = servings;
    }

    public LocalDate getCookedOn() {
        return DayKeys.parse(cookedOn);
    }

    public void setCookedOn(LocalDate cookedOn) {
        this.cookedOn = DayKeys.of(cookedOn);
    }

    /** One uuid for a database's food and the user's versions of it: the database's food's. */
    public String sameUuid() {
        return basedOn != null ? basedOn : getUuid();
    }

    public String getBasedOn() {
        return basedOn;
    }

    public void setBasedOn(String basedOn) {
        this.basedOn = basedOn;
    }

    public String getSharedFrom() {
        return sharedFrom;
    }

    public void setSharedFrom(String sharedFrom) {
        this.sharedFrom = sharedFrom;
    }

    public String getSharedBy() {
        return sharedBy;
    }

    public void setSharedBy(String sharedBy) {
        this.sharedBy = sharedBy;
    }

    public String getCopiedFrom() {
        return copiedFrom;
    }

    public Double getFryingBefore() {
        return fryingBefore;
    }

    public void setFryingBefore(Double fryingBefore) {
        this.fryingBefore = fryingBefore;
    }

    public Double getFryingAfter() {
        return fryingAfter;
    }

    public void setFryingAfter(Double fryingAfter) {
        this.fryingAfter = fryingAfter;
    }

    public Double getFryingCrumbs() {
        return fryingCrumbs;
    }

    public void setFryingCrumbs(Double fryingCrumbs) {
        this.fryingCrumbs = fryingCrumbs;
    }

    public Double getFryingLoss() {
        return fryingLoss;
    }

    public void setFryingLoss(Double fryingLoss) {
        this.fryingLoss = fryingLoss;
    }

    public String getFryingNote() {
        return fryingNote;
    }

    public void setFryingNote(String fryingNote) {
        this.fryingNote = fryingNote;
    }

    /** The oil the food took in frying: {@link #fryingUptake(Double, Double, Double, Double)} of the recipe's weights. */
    public double fryingUptake() {
        return fryingUptake(fryingBefore, fryingAfter, fryingCrumbs, fryingLoss);
    }

    /**
     * The oil a fried food took in: what the oil lost in weight, plus the crumbs that fell into it (they weigh on it
     * after), less what was lost otherwise (spattered, smoked). 0 when a weight is missing, never below 0.
     */
    public static double fryingUptake(Double before, Double after, Double crumbs, Double loss) {
        if (before == null || after == null) {
            return 0;
        }
        return Math.max(0, before - after + (crumbs == null ? 0 : crumbs) - (loss == null ? 0 : loss));
    }

    public void setCopiedFrom(String copiedFrom) {
        this.copiedFrom = copiedFrom;
    }

    /** A reference database's food not stored yet ({@code FoodService}): no id, known by its source's id. */
    public boolean isTransient() {
        return getId() == null && getSourceId() != null;
    }

    /** Stored foods are equal by id; transient ones by their source's id; other new foods only to themselves. */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Food that)) {
            return false;
        }
        if (getId() != null || that.getId() != null) {
            return java.util.Objects.equals(getId(), that.getId());
        }
        return isTransient() && java.util.Objects.equals(getSource(), that.getSource())
                && getSourceId().equals(that.getSourceId());
    }

    @Override
    public int hashCode() {
        return getId() != null ? getId().hashCode()
                : isTransient() ? java.util.Objects.hash(getSource(), getSourceId()) : System.identityHashCode(this);
    }
}
