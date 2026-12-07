package com.logictory.schematic;

import com.logictory.game.CircuitState;

/**
 * A named circuit snapshot. The key identifies the item in its source
 * (a database row id or a local file name).
 *
 * @param key     database row id or local file name, depending on {@code local}
 * @param name    display name chosen by the author
 * @param author  username of the author
 * @param circuit the decoded circuit
 * @param local   whether the schematic lives in a local file rather than the database
 */
public record Schematic(String key, String name, String author, CircuitState circuit, boolean local) {
}
