package com.logictory.level;

import java.time.LocalDateTime;

/**
 * A published level as listed in the Online Levels browser.
 *
 * @param id        database row id
 * @param authorId  user id of the author, used to offer Delete on one's own levels
 * @param author    username of the author
 * @param createdAt when it was uploaded (may be {@code null})
 * @param level     the decoded level
 */
public record OnlineLevelSummary(int id, int authorId, String author, LocalDateTime createdAt, Level level) {
}
