package org.telegram.ui;

import java.util.ArrayList;

/** One eligibility policy for row controls, individual menus and mixed selections. */
final class ColdStorageActions {
    static ArrayList<String> forFile(boolean confirmed, boolean local, boolean upload,
                                     boolean download, boolean paused, boolean failed, boolean offline) {
        ArrayList<String> actions = new ArrayList<>();
        if (upload || download) {
            String kind = upload ? "Upload" : "Download";
            actions.add((paused ? "Resume " : "Pause ") + kind);
            actions.add("Cancel " + kind);
        } else if (!confirmed && local) actions.add(failed ? "Retry Upload" : "Upload");
        if (confirmed || local) actions.add("Open");
        if (confirmed && !download) {
            actions.add("Download");
            if (!offline) actions.add("Save Offline");
        }
        if (!confirmed) actions.add("Check Confirmation");
        if (confirmed || local) actions.add("Share");
        if (offline) actions.add("Remove Offline Copy");
        return actions;
    }
}
