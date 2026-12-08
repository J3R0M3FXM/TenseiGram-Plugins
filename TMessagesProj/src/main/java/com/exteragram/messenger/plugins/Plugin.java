package com.exteragram.messenger.plugins;

/** Public metadata accessible to plugin settings factories. */
public final class Plugin {
    public final String id;
    public String name, version, description, author, error;
    public boolean enabled;
    public Plugin(String id) { this.id = id; }
}
