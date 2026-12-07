package com.logictory.schematic;

/**
 * Lightweight metadata for a saved or online schematic. The circuit data is loaded
 * on demand so browsing long lists does not decode every snapshot up front.
 *
 * @param key    database row id or local file name, depending on {@code local}
 * @param name   display name chosen by the author
 * @param author username of the author
 * @param local  whether the schematic lives in a local file rather than the database
 */
public record SchematicSummary(String key, String name, String author, boolean local) {
}
