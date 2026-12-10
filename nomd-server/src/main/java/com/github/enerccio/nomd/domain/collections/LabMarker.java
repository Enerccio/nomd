package com.github.enerccio.nomd.domain.collections;

import com.github.enerccio.nomd.loc.NM_L;

/**
 * The markers of blood tests nomd knows: their codes are stored in the results (never rename one), the unit is the one
 * a new result starts with (a lab may report another; a result keeps its own). Markers beyond these are the user's own
 * ({@code OwnLabMarker}).
 */
public enum LabMarker {

    WBC("wbc", LabCategory.BLOOD_COUNT, "10⁹/L", NM_L.ENUM_LAB_MARKER_WBC),
    RBC("rbc", LabCategory.BLOOD_COUNT, "10¹²/L", NM_L.ENUM_LAB_MARKER_RBC),
    HEMOGLOBIN("hemoglobin", LabCategory.BLOOD_COUNT, "g/L", NM_L.ENUM_LAB_MARKER_HEMOGLOBIN),
    HEMATOCRIT("hematocrit", LabCategory.BLOOD_COUNT, "L/L", NM_L.ENUM_LAB_MARKER_HEMATOCRIT),
    MCV("mcv", LabCategory.BLOOD_COUNT, "fL", NM_L.ENUM_LAB_MARKER_MCV),
    MCH("mch", LabCategory.BLOOD_COUNT, "pg", NM_L.ENUM_LAB_MARKER_MCH),
    MCHC("mchc", LabCategory.BLOOD_COUNT, "g/L", NM_L.ENUM_LAB_MARKER_MCHC),
    RDW("rdw", LabCategory.BLOOD_COUNT, "%", NM_L.ENUM_LAB_MARKER_RDW),
    PLATELETS("platelets", LabCategory.BLOOD_COUNT, "10⁹/L", NM_L.ENUM_LAB_MARKER_PLATELETS),
    MPV("mpv", LabCategory.BLOOD_COUNT, "fL", NM_L.ENUM_LAB_MARKER_MPV),
    NEUTROPHILS_SHARE("neutrophils_share", LabCategory.DIFFERENTIAL, "%", NM_L.ENUM_LAB_MARKER_NEUTROPHILS_SHARE),
    LYMPHOCYTES_SHARE("lymphocytes_share", LabCategory.DIFFERENTIAL, "%", NM_L.ENUM_LAB_MARKER_LYMPHOCYTES_SHARE),
    MONOCYTES_SHARE("monocytes_share", LabCategory.DIFFERENTIAL, "%", NM_L.ENUM_LAB_MARKER_MONOCYTES_SHARE),
    EOSINOPHILS_SHARE("eosinophils_share", LabCategory.DIFFERENTIAL, "%", NM_L.ENUM_LAB_MARKER_EOSINOPHILS_SHARE),
    BASOPHILS_SHARE("basophils_share", LabCategory.DIFFERENTIAL, "%", NM_L.ENUM_LAB_MARKER_BASOPHILS_SHARE),
    NEUTROPHILS("neutrophils", LabCategory.DIFFERENTIAL, "10⁹/L", NM_L.ENUM_LAB_MARKER_NEUTROPHILS),
    LYMPHOCYTES("lymphocytes", LabCategory.DIFFERENTIAL, "10⁹/L", NM_L.ENUM_LAB_MARKER_LYMPHOCYTES),
    MONOCYTES("monocytes", LabCategory.DIFFERENTIAL, "10⁹/L", NM_L.ENUM_LAB_MARKER_MONOCYTES),
    EOSINOPHILS("eosinophils", LabCategory.DIFFERENTIAL, "10⁹/L", NM_L.ENUM_LAB_MARKER_EOSINOPHILS),
    BASOPHILS("basophils", LabCategory.DIFFERENTIAL, "10⁹/L", NM_L.ENUM_LAB_MARKER_BASOPHILS),
    SODIUM("sodium", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_SODIUM),
    POTASSIUM("potassium", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_POTASSIUM),
    CHLORIDE("chloride", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_CHLORIDE),
    CALCIUM("calcium", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_CALCIUM),
    MAGNESIUM("magnesium", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_MAGNESIUM),
    PHOSPHATE("phosphate", LabCategory.ELECTROLYTES, "mmol/L", NM_L.ENUM_LAB_MARKER_PHOSPHATE),
    UREA("urea", LabCategory.KIDNEY, "mmol/L", NM_L.ENUM_LAB_MARKER_UREA),
    CREATININE("creatinine", LabCategory.KIDNEY, "µmol/L", NM_L.ENUM_LAB_MARKER_CREATININE),
    EGFR("egfr", LabCategory.KIDNEY, "mL/min/1.73 m²", NM_L.ENUM_LAB_MARKER_EGFR),
    URIC_ACID("uric_acid", LabCategory.KIDNEY, "µmol/L", NM_L.ENUM_LAB_MARKER_URIC_ACID),
    ALT("alt", LabCategory.LIVER, "µkat/L", NM_L.ENUM_LAB_MARKER_ALT),
    AST("ast", LabCategory.LIVER, "µkat/L", NM_L.ENUM_LAB_MARKER_AST),
    GGT("ggt", LabCategory.LIVER, "µkat/L", NM_L.ENUM_LAB_MARKER_GGT),
    ALP("alp", LabCategory.LIVER, "µkat/L", NM_L.ENUM_LAB_MARKER_ALP),
    BILIRUBIN("bilirubin", LabCategory.LIVER, "µmol/L", NM_L.ENUM_LAB_MARKER_BILIRUBIN),
    ALBUMIN("albumin", LabCategory.LIVER, "g/L", NM_L.ENUM_LAB_MARKER_ALBUMIN),
    TOTAL_PROTEIN("total_protein", LabCategory.LIVER, "g/L", NM_L.ENUM_LAB_MARKER_TOTAL_PROTEIN),
    GLUCOSE("glucose", LabCategory.GLUCOSE, "mmol/L", NM_L.ENUM_LAB_MARKER_GLUCOSE),
    HBA1C("hba1c", LabCategory.GLUCOSE, "mmol/mol", NM_L.ENUM_LAB_MARKER_HBA1C),
    INSULIN("insulin", LabCategory.GLUCOSE, "mU/L", NM_L.ENUM_LAB_MARKER_INSULIN),
    CHOLESTEROL("cholesterol", LabCategory.LIPIDS, "mmol/L", NM_L.ENUM_LAB_MARKER_CHOLESTEROL),
    HDL("hdl", LabCategory.LIPIDS, "mmol/L", NM_L.ENUM_LAB_MARKER_HDL),
    LDL("ldl", LabCategory.LIPIDS, "mmol/L", NM_L.ENUM_LAB_MARKER_LDL),
    NON_HDL("non_hdl", LabCategory.LIPIDS, "mmol/L", NM_L.ENUM_LAB_MARKER_NON_HDL),
    TRIGLYCERIDES("triglycerides", LabCategory.LIPIDS, "mmol/L", NM_L.ENUM_LAB_MARKER_TRIGLYCERIDES),
    APOB("apob", LabCategory.LIPIDS, "g/L", NM_L.ENUM_LAB_MARKER_APOB),
    LPA("lpa", LabCategory.LIPIDS, "nmol/L", NM_L.ENUM_LAB_MARKER_LPA),
    TSH("tsh", LabCategory.THYROID, "mU/L", NM_L.ENUM_LAB_MARKER_TSH),
    FT4("ft4", LabCategory.THYROID, "pmol/L", NM_L.ENUM_LAB_MARKER_FT4),
    FT3("ft3", LabCategory.THYROID, "pmol/L", NM_L.ENUM_LAB_MARKER_FT3),
    IRON("iron", LabCategory.IRON, "µmol/L", NM_L.ENUM_LAB_MARKER_IRON),
    FERRITIN("ferritin", LabCategory.IRON, "µg/L", NM_L.ENUM_LAB_MARKER_FERRITIN),
    TRANSFERRIN("transferrin", LabCategory.IRON, "g/L", NM_L.ENUM_LAB_MARKER_TRANSFERRIN),
    TRANSFERRIN_SATURATION("transferrin_saturation", LabCategory.IRON, "%", NM_L.ENUM_LAB_MARKER_TRANSFERRIN_SATURATION),
    VITAMIN_D("vitamin_d", LabCategory.VITAMINS, "nmol/L", NM_L.ENUM_LAB_MARKER_VITAMIN_D),
    VITAMIN_B12("vitamin_b12", LabCategory.VITAMINS, "pmol/L", NM_L.ENUM_LAB_MARKER_VITAMIN_B12),
    FOLATE("folate", LabCategory.VITAMINS, "nmol/L", NM_L.ENUM_LAB_MARKER_FOLATE),
    ZINC("zinc", LabCategory.VITAMINS, "µmol/L", NM_L.ENUM_LAB_MARKER_ZINC),
    SELENIUM("selenium", LabCategory.VITAMINS, "µmol/L", NM_L.ENUM_LAB_MARKER_SELENIUM),
    CRP("crp", LabCategory.INFLAMMATION, "mg/L", NM_L.ENUM_LAB_MARKER_CRP),
    HOMOCYSTEINE("homocysteine", LabCategory.INFLAMMATION, "µmol/L", NM_L.ENUM_LAB_MARKER_HOMOCYSTEINE),
    TESTOSTERONE("testosterone", LabCategory.HORMONES, "nmol/L", NM_L.ENUM_LAB_MARKER_TESTOSTERONE),
    CORTISOL("cortisol", LabCategory.HORMONES, "nmol/L", NM_L.ENUM_LAB_MARKER_CORTISOL);

    private final String code;
    private final LabCategory category;
    private final String unit;
    private final NM_L label;

    LabMarker(String code, LabCategory category, String unit, NM_L label) {
        this.code = code;
        this.category = category;
        this.unit = unit;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public LabCategory getCategory() {
        return category;
    }

    /** The usual unit (SI). */
    public String getUnit() {
        return unit;
    }

    public NM_L getLabel() {
        return label;
    }

    /** The marker of the code, {@code null} when it is none of these. */
    public static LabMarker ofCode(String code) {
        if (code == null) {
            return null;
        }
        for (LabMarker marker : values()) {
            if (marker.code.equals(code)) {
                return marker;
            }
        }
        return null;
    }
}
