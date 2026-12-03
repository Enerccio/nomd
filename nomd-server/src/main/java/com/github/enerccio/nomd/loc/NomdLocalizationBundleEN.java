package com.github.enerccio.nomd.loc;

import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.TextBundleBase;

/**
 * nomd's texts in English, the default language: every key of {@link NM_L} has one here.
 */
public class NomdLocalizationBundleEN extends TextBundleBase<NM_L> {

    public NomdLocalizationBundleEN() {
        super(NM_L.class);
    }

    @Override
    public Language getLanguage() {
        return Language.EN;
    }

    @Override
    protected void loadMessages() {
        // --- LABEL ---
        setValue(NM_L.LABEL_LOGOUT, "Logout");
        setValue(NM_L.LABEL_MODELS, "Inference Providers");
        setValue(NM_L.LABEL_ADD_MODEL, "Add Inference Provider");
        setValue(NM_L.LABEL_ADMIN, "Admin");
        setValue(NM_L.LABEL_SETTINGS, "Settings");
        setValue(NM_L.LABEL_DEFAULT_MODEL, "Default Model");
        setValue(NM_L.LABEL_EXTENSIONS, "Extensions");
        setValue(NM_L.LABEL_UPLOAD_EXTENSION, "Load Extension (.jar)");
        setValue(NM_L.LABEL_UNLOAD_EXTENSION, "Unload");
        setValue(NM_L.LABEL_BUNDLE_ID, "ID");
        setValue(NM_L.LABEL_BUNDLE_NAME, "Extension Name");
        setValue(NM_L.LABEL_BUNDLE_VERSION, "Version");
        setValue(NM_L.LABEL_ACTIONS, "Actions");
        setValue(NM_L.LABEL_EXTENSION_SETTINGS, "Extension Settings");
        setValue(NM_L.LABEL_USERS, "Users");
        setValue(NM_L.LABEL_ADD_USER, "Add User");
        setValue(NM_L.LABEL_DATABASE_BACKUPS, "Database Backups");
        setValue(NM_L.LABEL_CLEANUP, "Cleanup");
        setValue(NM_L.LABEL_DISCARD_CHANGES, "Discard Changes");
        setValue(NM_L.LABEL_RESOURCES, "Resources");
        setValue(NM_L.LABEL_LINKED_OBJECT, "Used by");
        setValue(NM_L.LABEL_REPLACE_CONTENT, "Replace content");
        setValue(NM_L.LABEL_BUNDLE_VERIFICATION, "Verification");
        setValue(NM_L.LABEL_VERIFICATION_REPORT, "Verification Report");
        setValue(NM_L.LABEL_VALID, "Valid");
        setValue(NM_L.LABEL_INVALID, "Invalid");
        setValue(NM_L.LABEL_APP_DESC, "Self-hosted nutrition tracker with LLM");
        setValue(NM_L.LABEL_START, "Start");
        setValue(NM_L.LABEL_SHARED, "Shared");
        setValue(NM_L.LABEL_SHA256, "SHA-256");
        setValue(NM_L.LABEL_DIARY, "Diary");
        setValue(NM_L.LABEL_IMPORT_CRONOMETER, "Import from Cronometer");
        setValue(NM_L.LABEL_FOOD_DATABASES, "Food databases");

        // --- ENUM ---
        setValue(NM_L.ENUM_BUNDLE_STATE_UNINSTALLED, "Uninstalled");
        setValue(NM_L.ENUM_BUNDLE_STATE_INSTALLED, "Installed");
        setValue(NM_L.ENUM_BUNDLE_STATE_RESOLVED, "Resolved");
        setValue(NM_L.ENUM_BUNDLE_STATE_STARTING, "Starting");
        setValue(NM_L.ENUM_BUNDLE_STATE_STOPPING, "Stopping");
        setValue(NM_L.ENUM_BUNDLE_STATE_ACTIVE, "Active");
        setValue(NM_L.ENUM_BUNDLE_STATE_UNKNOWN, "Unknown (%d)");
        setValue(NM_L.ENUM_BUNDLE_STATE_STOPPED, "Stopped");
        setValue(NM_L.ENUM_DOMAIN_FOOD, "Food");
        setValue(NM_L.ENUM_DOMAIN_FOOD_NUTRIENT, "Nutrient value");
        setValue(NM_L.ENUM_DOMAIN_RECIPE_INGREDIENT, "Recipe ingredient");
        setValue(NM_L.ENUM_DOMAIN_COOKWARE, "Cookware");
        setValue(NM_L.ENUM_DOMAIN_BATCH, "Batch");
        setValue(NM_L.ENUM_DOMAIN_DIARY_ENTRY, "Diary entry");
        setValue(NM_L.ENUM_DOMAIN_DIARY_DAY, "Diary day");
        setValue(NM_L.ENUM_DOMAIN_NUTRIENT_TARGET, "Nutrient target");
        setValue(NM_L.ENUM_DOMAIN_BIOMETRIC, "Biometric");
        setValue(NM_L.ENUM_DOMAIN_EXERCISE, "Exercise");
        setValue(NM_L.ENUM_NUTRIENT_ENERGY, "Energy");
        setValue(NM_L.ENUM_NUTRIENT_WATER, "Water");
        setValue(NM_L.ENUM_NUTRIENT_CAFFEINE, "Caffeine");
        setValue(NM_L.ENUM_NUTRIENT_ALCOHOL, "Alcohol");
        setValue(NM_L.ENUM_NUTRIENT_OXALATE, "Oxalate");
        setValue(NM_L.ENUM_NUTRIENT_PHYTATE, "Phytate");
        setValue(NM_L.ENUM_NUTRIENT_CARBS, "Carbs");
        setValue(NM_L.ENUM_NUTRIENT_FIBER, "Fiber");
        setValue(NM_L.ENUM_NUTRIENT_FIBER_SOLUBLE, "Soluble Fiber");
        setValue(NM_L.ENUM_NUTRIENT_FIBER_INSOLUBLE, "Insoluble Fiber");
        setValue(NM_L.ENUM_NUTRIENT_STARCH, "Starch");
        setValue(NM_L.ENUM_NUTRIENT_SUGARS, "Sugars");
        setValue(NM_L.ENUM_NUTRIENT_FAT, "Fat");
        setValue(NM_L.ENUM_NUTRIENT_CHOLESTEROL, "Cholesterol");
        setValue(NM_L.ENUM_NUTRIENT_SATURATED, "Saturated");
        setValue(NM_L.ENUM_NUTRIENT_MONOUNSATURATED, "Monounsaturated");
        setValue(NM_L.ENUM_NUTRIENT_POLYUNSATURATED, "Polyunsaturated");
        setValue(NM_L.ENUM_NUTRIENT_OMEGA_3, "Omega-3");
        setValue(NM_L.ENUM_NUTRIENT_ALA, "ALA");
        setValue(NM_L.ENUM_NUTRIENT_EPA, "EPA");
        setValue(NM_L.ENUM_NUTRIENT_DHA, "DHA");
        setValue(NM_L.ENUM_NUTRIENT_OMEGA_6, "Omega-6");
        setValue(NM_L.ENUM_NUTRIENT_LA, "LA");
        setValue(NM_L.ENUM_NUTRIENT_AA, "AA");
        setValue(NM_L.ENUM_NUTRIENT_TRANS, "Trans-Fats");
        setValue(NM_L.ENUM_NUTRIENT_PROTEIN, "Protein");
        setValue(NM_L.ENUM_NUTRIENT_CYSTINE, "Cystine");
        setValue(NM_L.ENUM_NUTRIENT_HISTIDINE, "Histidine");
        setValue(NM_L.ENUM_NUTRIENT_ISOLEUCINE, "Isoleucine");
        setValue(NM_L.ENUM_NUTRIENT_LEUCINE, "Leucine");
        setValue(NM_L.ENUM_NUTRIENT_LYSINE, "Lysine");
        setValue(NM_L.ENUM_NUTRIENT_METHIONINE, "Methionine");
        setValue(NM_L.ENUM_NUTRIENT_PHENYLALANINE, "Phenylalanine");
        setValue(NM_L.ENUM_NUTRIENT_THREONINE, "Threonine");
        setValue(NM_L.ENUM_NUTRIENT_TRYPTOPHAN, "Tryptophan");
        setValue(NM_L.ENUM_NUTRIENT_TYROSINE, "Tyrosine");
        setValue(NM_L.ENUM_NUTRIENT_VALINE, "Valine");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B1, "B1 (Thiamine)");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B2, "B2 (Riboflavin)");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B3, "B3 (Niacin)");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B5, "B5 (Pantothenic Acid)");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B6, "B6 (Pyridoxine)");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_B12, "B12 (Cobalamin)");
        setValue(NM_L.ENUM_NUTRIENT_FOLATE, "Folate");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_A, "Vitamin A");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_C, "Vitamin C");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_D, "Vitamin D");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_E, "Vitamin E");
        setValue(NM_L.ENUM_NUTRIENT_VITAMIN_K, "Vitamin K");
        setValue(NM_L.ENUM_NUTRIENT_CALCIUM, "Calcium");
        setValue(NM_L.ENUM_NUTRIENT_COPPER, "Copper");
        setValue(NM_L.ENUM_NUTRIENT_IRON, "Iron");
        setValue(NM_L.ENUM_NUTRIENT_MAGNESIUM, "Magnesium");
        setValue(NM_L.ENUM_NUTRIENT_MANGANESE, "Manganese");
        setValue(NM_L.ENUM_NUTRIENT_PHOSPHORUS, "Phosphorus");
        setValue(NM_L.ENUM_NUTRIENT_POTASSIUM, "Potassium");
        setValue(NM_L.ENUM_NUTRIENT_SELENIUM, "Selenium");
        setValue(NM_L.ENUM_NUTRIENT_SODIUM, "Sodium");
        setValue(NM_L.ENUM_NUTRIENT_ZINC, "Zinc");
        setValue(NM_L.ENUM_NUTRIENT_ASH, "Ash");
        setValue(NM_L.ENUM_NUTRIENT_BETA_HYDROXYBUTYRATE, "Beta-Hydroxybutyrate");
        setValue(NM_L.ENUM_NUTRIENT_ADDED_SUGARS, "Added Sugars");
        setValue(NM_L.ENUM_NUTRIENT_SUCROSE, "Sucrose");
        setValue(NM_L.ENUM_NUTRIENT_GLUCOSE, "Glucose");
        setValue(NM_L.ENUM_NUTRIENT_FRUCTOSE, "Fructose");
        setValue(NM_L.ENUM_NUTRIENT_LACTOSE, "Lactose");
        setValue(NM_L.ENUM_NUTRIENT_MALTOSE, "Maltose");
        setValue(NM_L.ENUM_NUTRIENT_GALACTOSE, "Galactose");
        setValue(NM_L.ENUM_NUTRIENT_SUGAR_ALCOHOL, "Sugar Alcohol");
        setValue(NM_L.ENUM_NUTRIENT_ALLULOSE, "Allulose");
        setValue(NM_L.ENUM_NUTRIENT_PHYTOSTEROL, "Phytosterol");
        setValue(NM_L.ENUM_NUTRIENT_ALANINE, "Alanine");
        setValue(NM_L.ENUM_NUTRIENT_ARGININE, "Arginine");
        setValue(NM_L.ENUM_NUTRIENT_ASPARTIC_ACID, "Aspartic acid");
        setValue(NM_L.ENUM_NUTRIENT_GLUTAMIC_ACID, "Glutamic acid");
        setValue(NM_L.ENUM_NUTRIENT_GLYCINE, "Glycine");
        setValue(NM_L.ENUM_NUTRIENT_PROLINE, "Proline");
        setValue(NM_L.ENUM_NUTRIENT_SERINE, "Serine");
        setValue(NM_L.ENUM_NUTRIENT_HYDROXYPROLINE, "Hydroxyproline");
        setValue(NM_L.ENUM_NUTRIENT_RETINOL, "Retinol");
        setValue(NM_L.ENUM_NUTRIENT_ALPHA_CAROTENE, "Alpha-carotene");
        setValue(NM_L.ENUM_NUTRIENT_BETA_CAROTENE, "Beta-carotene");
        setValue(NM_L.ENUM_NUTRIENT_BETA_CRYPTOXANTHIN, "Beta-cryptoxanthin");
        setValue(NM_L.ENUM_NUTRIENT_LUTEIN_ZEAXANTHIN, "Lutein+Zeaxanthin");
        setValue(NM_L.ENUM_NUTRIENT_LYCOPENE, "Lycopene");
        setValue(NM_L.ENUM_NUTRIENT_TOCOPHEROL_BETA, "Beta Tocopherol");
        setValue(NM_L.ENUM_NUTRIENT_TOCOPHEROL_GAMMA, "Gamma Tocopherol");
        setValue(NM_L.ENUM_NUTRIENT_TOCOPHEROL_DELTA, "Delta Tocopherol");
        setValue(NM_L.ENUM_NUTRIENT_CHOLINE, "Choline");
        setValue(NM_L.ENUM_NUTRIENT_BIOTIN, "Biotin");
        setValue(NM_L.ENUM_NUTRIENT_IODINE, "Iodine");
        setValue(NM_L.ENUM_NUTRIENT_CHROMIUM, "Chromium");
        setValue(NM_L.ENUM_NUTRIENT_MOLYBDENUM, "Molybdenum");
        setValue(NM_L.ENUM_NUTRIENT_FLUORIDE, "Fluoride");
        setValue(NM_L.ENUM_FOOD_KIND_FOOD, "Food");
        setValue(NM_L.ENUM_FOOD_KIND_RECIPE, "Recipe");
        setValue(NM_L.ENUM_FOOD_KIND_SUPPLEMENT, "Supplement");
        setValue(NM_L.ENUM_FOOD_STATE_AS_SOLD, "As sold");
        setValue(NM_L.ENUM_FOOD_STATE_AS_PREPARED, "As prepared");
        setValue(NM_L.ENUM_PROVENANCE_LABEL, "Label");
        setValue(NM_L.ENUM_PROVENANCE_LABEL_PHOTO, "Label photo");
        setValue(NM_L.ENUM_PROVENANCE_MANUFACTURER, "Manufacturer");
        setValue(NM_L.ENUM_PROVENANCE_WEBSITE, "Website");
        setValue(NM_L.ENUM_PROVENANCE_DATABASE, "Database");
        setValue(NM_L.ENUM_PROVENANCE_ESTIMATE, "Estimate");
        setValue(NM_L.ENUM_PROVENANCE_IMPORT, "Import");
        setValue(NM_L.ENUM_BATCH_STATUS_OPEN, "Open");
        setValue(NM_L.ENUM_BATCH_STATUS_FINISHED, "Finished");
        setValue(NM_L.ENUM_BATCH_STATUS_DISCARDED, "Discarded");
        setValue(NM_L.ENUM_FOOD_DATABASE_USDA_FOUNDATION, "USDA FoodData Central: Foundation Foods");
        setValue(NM_L.ENUM_FOOD_DATABASE_USDA_SR_LEGACY, "USDA FoodData Central: SR Legacy");
        setValue(NM_L.ENUM_FOOD_DATABASE_USDA_FNDDS, "USDA FoodData Central: FNDDS");
        setValue(NM_L.ENUM_FOOD_DATABASE_BLS, "Bundeslebensmittelschlüssel (BLS) 4.0");
        setValue(NM_L.ENUM_FOOD_DATABASE_NUTRIDATABAZE, "NutriDatabáze.cz");
        setValue(NM_L.ENUM_FOOD_DATABASE_FORMAT_USDA_JSON, "a USDA FoodData Central download");
        setValue(NM_L.ENUM_FOOD_DATABASE_FORMAT_BLS_XLSX, "a BLS workbook");
        setValue(NM_L.ENUM_FOOD_DATABASE_FORMAT_NUTRIDATABAZE_CSV, "a NutriDatabáze export");

        // --- ERROR ---
        setValue(NM_L.ERROR_EXTENSION_INSTALL_FAILED, "Failed to load extension: %s");
        setValue(NM_L.ERROR_EXTENSION_UNINSTALL_FAILED, "Failed to unload extension: %s");
        setValue(NM_L.ERROR_INVALID_IMAGE, "The file is not a PNG, JPEG, GIF or WebP image, or it is larger than 10 MB.");
        setValue(NM_L.ERROR_EXTENSION_INCOMPATIBLE, "Extension %s does not fit this version of nomd and was not loaded.");
        setValue(NM_L.ERROR_EXTENSION_START_FAILED, "Failed to start extension: %s");
        setValue(NM_L.ERROR_EXTENSION_STOP_FAILED, "Failed to stop extension: %s");
        setValue(NM_L.ERROR_CRONOMETER_IMPORT, "Not a Cronometer export of custom foods or recipes: %s");
        setValue(NM_L.ERROR_FOOD_DATABASE_IMPORT, "The file could not be imported: %s");
        setValue(NM_L.ERROR_FOOD_DATABASE_IMPORT_RUNNING, "A food database import is already running.");
        setValue(NM_L.ERROR_FOOD_DATABASE_WRONG_FILE, "This file is not %s: it looks like %s.");
        setValue(NM_L.ERROR_FOOD_DATABASE_UNKNOWN_FILE, "This file is not %s.");

        // --- MSG ---
        setValue(NM_L.MSG_EXTENSION_INSTALLED_SUCCESS, "Extension loaded successfully.");
        setValue(NM_L.MSG_EXTENSION_UNINSTALLED_SUCCESS, "Extension unloaded successfully.");
        setValue(NM_L.MSG_CONFIRM_UNLOAD_EXTENSION, "Extension \"%s\" will be unloaded and its JAR deleted from the extensions folder. Continue?");
        setValue(NM_L.MSG_CANNOT_DELETE_SELF, "You cannot delete your own account.");
        setValue(NM_L.MSG_UNSAVED_SETTINGS, "Unsaved changes - save or discard them to leave the tab.");
        setValue(NM_L.MSG_RESOURCE_NOT_LINKED, "nothing");
        setValue(NM_L.MSG_RESOURCE_LINK_MISSING, "%s (gone)");
        setValue(NM_L.MSG_RESOURCE_REPLACED, "The content was replaced.");
        setValue(NM_L.MSG_CONFIRM_DELETE_RESOURCES, "Delete %s selected resources? Whatever uses them will lose them. The files stay in the data folder.");
        setValue(NM_L.MSG_RESOURCES_EMPTY, "There are no resources yet. Files you attach to your chats are listed here.");
        setValue(NM_L.MSG_EXTENSION_STARTED, "Extension started.");
        setValue(NM_L.MSG_EXTENSION_STOPPED, "Extension stopped.");
        setValue(NM_L.MSG_COPIED_TO_CLIPBOARD, "Copied to clipboard");
        setValue(NM_L.MSG_DIARY_NOT_YET, "The food diary is not built yet. For now the workspace has the platform's parts: settings, models, resources and the trash.");
        setValue(NM_L.MSG_CRONOMETER_IMPORT_HINT, "Upload the custom foods file first, then the recipes file. Importing a file again updates what it imported before.");
        setValue(NM_L.MSG_CRONOMETER_IMPORTED, "Imported %d foods and %d recipes; %d foods from Cronometer's databases wait to be matched. %d warnings.");
        setValue(NM_L.MSG_FOOD_DATABASE_IMPORT_HINT, "Download a database's file from its page and upload it as it is on that database's card; a file of another database is refused. The foods are shared by all users; whether a database's licence allows that on this server is the administrator's responsibility. Uploading a newer release updates the foods imported before.");
        setValue(NM_L.MSG_FOOD_DATABASE_IMPORT_STARTED, "The import runs in the background and takes a few minutes; you may leave this page.");
        setValue(NM_L.MSG_FOOD_DATABASE_IMPORT_PROGRESS, "%d foods read");
        setValue(NM_L.MSG_FOOD_DATABASE_IMPORTED, "Imported %d foods (%d new, %d left out). %d warnings.");
        setValue(NM_L.MSG_FOOD_DATABASE_USDA_FOUNDATION, "US raw and lightly processed foods with new analyses (about 420 foods, few amino acids and vitamins). File: the Foundation Foods JSON ZIP (FoodData_Central_foundation_food_json_….zip). Licence: public domain (CC0).");
        setValue(NM_L.MSG_FOOD_DATABASE_USDA_SR_LEGACY, "The classic US database, final release of 2018 (about 7,800 foods, the most complete nutrients). File: the SR Legacy JSON ZIP (FoodData_Central_sr_legacy_food_json_2018-04.zip). Licence: public domain (CC0).");
        setValue(NM_L.MSG_FOOD_DATABASE_USDA_FNDDS, "American dishes as eaten (about 5,400 foods, no amino acids). File: the FNDDS (survey) JSON ZIP (FoodData_Central_survey_food_json_….zip). Licence: public domain (CC0).");
        setValue(NM_L.MSG_FOOD_DATABASE_BLS, "The German national database, Central European foods (7,140 foods, 138 nutrients, no portions). File: BLS_4_0_Daten_2025_DE.xlsx or the English BLS_4_0_Data_2025_EN.xlsx. Licence: CC BY 4.0, Max Rubner-Institut.");
        setValue(NM_L.MSG_FOOD_DATABASE_NUTRIDATABAZE, "The Czech database of ÚZEI (about 1,100 foods, basic nutrients only: energy, fats, carbohydrates, sugars, fiber, protein, salt). File: the data export CSV, after a free registration. Licence: the data may not be passed on; cite NutriDatabaze.cz, its version, ÚZEI, Praha.");
        setValue(NM_L.MSG_FOOD_DATABASE_COUNT, "%d foods on this server");
    }
}
