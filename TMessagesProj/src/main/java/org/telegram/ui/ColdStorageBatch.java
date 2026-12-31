package org.telegram.ui;

// Owned by one picker result. Concurrent batches never share decisions.
final class ColdStorageBatch {
    enum Action { OVERWRITE, RENAME, SKIP }

    Action duplicateChoice;
    private Action action;
    private boolean overwriteDifferent;

    Action remembered(boolean identical) {
        // A match by hash alone never authorizes replacing different bytes.
        if (action == Action.OVERWRITE && !identical && !overwriteDifferent) return null;
        return action;
    }

    void remember(Action choice, boolean identical) {
        action = choice;
        overwriteDifferent = !identical && choice == Action.OVERWRITE;
    }

    static String copyName(ColdStorageIndex index, String path, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; ; i++) {
            String candidate = base + " (" + i + ")" + extension;
            if (index.find(path, candidate, false) == null && index.find(path, candidate, true) == null)
                return candidate;
        }
    }
}
