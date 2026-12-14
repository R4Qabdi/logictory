package com.logictory.level;

/** Raised when a level draft or online level cannot be read or written; the message is player-facing. */
public class LevelStoreException extends Exception {
    public LevelStoreException(String message) {
        super(message);
    }

    public LevelStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
