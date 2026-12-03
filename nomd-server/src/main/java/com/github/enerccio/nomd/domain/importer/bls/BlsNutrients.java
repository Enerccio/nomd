package com.github.enerccio.nomd.domain.importer.bls;

import com.github.enerccio.nomd.domain.collections.Nutrient;

import java.util.Map;
import java.util.Set;

import static java.util.Map.entry;

/**
 * The component codes of the Bundeslebensmittelschlüssel (BLS 4.0; EuroFIR / INFOODS style, "ENERCC", "F18:3CN3") and
 * nomd's catalog. The unit of each value comes from its column header and is converted to the catalog's.
 */
final class BlsNutrients {

    /** The codes taken as they are. */
    static final Map<String, Nutrient> DIRECT = Map.ofEntries(
            entry("ENERCC", Nutrient.ENERGY),
            entry("WATER", Nutrient.WATER),
            entry("PROT625", Nutrient.PROTEIN),
            entry("FAT", Nutrient.FAT),
            entry("ALC", Nutrient.ALCOHOL),
            entry("ASH", Nutrient.ASH),
            entry("FIBT", Nutrient.FIBER),
            entry("FIBSOL", Nutrient.FIBER_SOLUBLE),
            entry("FIBINS", Nutrient.FIBER_INSOLUBLE),
            entry("STARCH", Nutrient.STARCH),
            entry("SUGAR", Nutrient.SUGARS),
            entry("SUCS", Nutrient.SUCROSE),
            entry("GLUS", Nutrient.GLUCOSE),
            entry("FRUS", Nutrient.FRUCTOSE),
            entry("LACS", Nutrient.LACTOSE),
            entry("MALS", Nutrient.MALTOSE),
            entry("GALS", Nutrient.GALACTOSE),
            entry("POLYL", Nutrient.SUGAR_ALCOHOL),
            entry("CHORL", Nutrient.CHOLESTEROL),
            entry("FASAT", Nutrient.SATURATED),
            entry("FAMS", Nutrient.MONOUNSATURATED),
            entry("FAPU", Nutrient.POLYUNSATURATED),
            entry("FAPUN3", Nutrient.OMEGA_3),
            entry("F18:3CN3", Nutrient.ALA),
            entry("F20:5CN3", Nutrient.EPA),
            entry("F22:6CN3", Nutrient.DHA),
            entry("FAPUN6", Nutrient.OMEGA_6),
            entry("F18:2CN6", Nutrient.LA),
            entry("F20:4CN6", Nutrient.AA),
            entry("ILE", Nutrient.ISOLEUCINE),
            entry("LEU", Nutrient.LEUCINE),
            entry("LYS", Nutrient.LYSINE),
            entry("MET", Nutrient.METHIONINE),
            entry("PHE", Nutrient.PHENYLALANINE),
            entry("THR", Nutrient.THREONINE),
            entry("TRP", Nutrient.TRYPTOPHAN),
            entry("VAL", Nutrient.VALINE),
            entry("HIS", Nutrient.HISTIDINE),
            entry("ALA", Nutrient.ALANINE),
            entry("ARG", Nutrient.ARGININE),
            entry("ASP", Nutrient.ASPARTIC_ACID),
            // cysteine for cystine (two cysteines): the same grams within 1 %, as for USDA's 526; the documentation
            // calls it CYS, the file of 2025 CYSTE
            entry("CYSTE", Nutrient.CYSTINE),
            entry("CYS", Nutrient.CYSTINE),
            entry("GLU", Nutrient.GLUTAMIC_ACID),
            entry("GLY", Nutrient.GLYCINE),
            entry("PRO", Nutrient.PROLINE),
            entry("SER", Nutrient.SERINE),
            entry("TYR", Nutrient.TYROSINE),
            entry("VITAA", Nutrient.VITAMIN_A),
            entry("RETOL", Nutrient.RETINOL),
            entry("CARTB", Nutrient.BETA_CAROTENE),
            entry("VITD", Nutrient.VITAMIN_D),
            entry("VITE", Nutrient.VITAMIN_E),
            entry("TOCPHB", Nutrient.TOCOPHEROL_BETA),
            entry("TOCPHG", Nutrient.TOCOPHEROL_GAMMA),
            entry("TOCPHD", Nutrient.TOCOPHEROL_DELTA),
            // the catalog's vitamin K is phylloquinone (USDA 430); BLS's VITK adds the menaquinones
            entry("VITK1", Nutrient.VITAMIN_K),
            entry("THIA", Nutrient.VITAMIN_B1),
            entry("RIBF", Nutrient.VITAMIN_B2),
            entry("NIA", Nutrient.VITAMIN_B3),
            entry("PANTAC", Nutrient.VITAMIN_B5),
            entry("VITB6", Nutrient.VITAMIN_B6),
            entry("BIOT", Nutrient.BIOTIN),
            entry("FOL", Nutrient.FOLATE),
            entry("VITB12", Nutrient.VITAMIN_B12),
            entry("VITC", Nutrient.VITAMIN_C),
            entry("NA", Nutrient.SODIUM),
            entry("K", Nutrient.POTASSIUM),
            entry("CA", Nutrient.CALCIUM),
            entry("MG", Nutrient.MAGNESIUM),
            entry("P", Nutrient.PHOSPHORUS),
            entry("FE", Nutrient.IRON),
            entry("ZN", Nutrient.ZINC),
            entry("ID", Nutrient.IODINE),
            entry("CU", Nutrient.COPPER),
            entry("MN", Nutrient.MANGANESE),
            entry("FD", Nutrient.FLUORIDE),
            entry("CR", Nutrient.CHROMIUM),
            entry("MO", Nutrient.MOLYBDENUM));

    /** Energy in kJ: only where the kcal value is missing. */
    static final String ENERGY_KJ = "ENERCJ";

    /** Available carbohydrates: the catalog's carbohydrates are these and the fiber. */
    static final String AVAILABLE_CARBS = "CHO";

    /**
     * Codes used otherwise or that repeat other columns (sums of components taken one by one, salt as sodium, the old
     * retinol equivalent, alpha-tocopherol as vitamin E): not reported as missing from the catalog.
     */
    static final Set<String> HANDLED = Set.of(ENERGY_KJ, AVAILABLE_CARBS, "MNSAC", "DISAC", "AAE9", "NIAEQ", "NACL",
            "VITA", "VITK", "TOCPHA");

    private BlsNutrients() {
    }
}
