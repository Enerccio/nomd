package com.github.enerccio.nomd.api;

import com.github.enerccio.nomd.ui.workspace.diary.PhotoLogDialog;

import java.io.IOException;

/** Photos sent to the API: scaled and turned upright as the web's photo dialogs do it, refused when not an image. */
final class Photos {

    private Photos() {
    }

    /** The photo as a JPEG of at most {@link PhotoLogDialog#MAX_SIDE} px on the longest side. */
    static byte[] scaled(byte[] photo) {
        try {
            return PhotoLogDialog.scaled(photo, PhotoLogDialog.MAX_SIDE);
        } catch (IOException e) {
            throw new IllegalArgumentException("Not an image (JPEG, PNG, HEIC is not read: send JPEG)");
        }
    }
}
