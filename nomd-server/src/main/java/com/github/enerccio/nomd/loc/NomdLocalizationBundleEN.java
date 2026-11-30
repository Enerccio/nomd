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

        // --- ENUM ---
        setValue(NM_L.ENUM_BUNDLE_STATE_UNINSTALLED, "Uninstalled");
        setValue(NM_L.ENUM_BUNDLE_STATE_INSTALLED, "Installed");
        setValue(NM_L.ENUM_BUNDLE_STATE_RESOLVED, "Resolved");
        setValue(NM_L.ENUM_BUNDLE_STATE_STARTING, "Starting");
        setValue(NM_L.ENUM_BUNDLE_STATE_STOPPING, "Stopping");
        setValue(NM_L.ENUM_BUNDLE_STATE_ACTIVE, "Active");
        setValue(NM_L.ENUM_BUNDLE_STATE_UNKNOWN, "Unknown (%d)");
        setValue(NM_L.ENUM_BUNDLE_STATE_STOPPED, "Stopped");

        // --- ERROR ---
        setValue(NM_L.ERROR_EXTENSION_INSTALL_FAILED, "Failed to load extension: %s");
        setValue(NM_L.ERROR_EXTENSION_UNINSTALL_FAILED, "Failed to unload extension: %s");
        setValue(NM_L.ERROR_INVALID_IMAGE, "The file is not a PNG, JPEG, GIF or WebP image, or it is larger than 10 MB.");
        setValue(NM_L.ERROR_EXTENSION_INCOMPATIBLE, "Extension %s does not fit this version of nomd and was not loaded.");
        setValue(NM_L.ERROR_EXTENSION_START_FAILED, "Failed to start extension: %s");
        setValue(NM_L.ERROR_EXTENSION_STOP_FAILED, "Failed to stop extension: %s");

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
    }
}
