#pragma once

#include <QString>
#include <QtGlobal>

/**
 * One flashed unit of text during playback: `chunkSize` words joined by
 * spaces. `orpIndex` is the character offset within `displayText` of the
 * pivot letter to highlight (the "Optimal Recognition Point").
 */
struct RsvpChunk {
    QString displayText;
    int orpIndex = 0;
    qint64 delayMillis = 0;
    bool isParagraphEnd = false;
    /** The chunk's last non-space character is `.`, `!`, or `?`. Used to cut
     *  off the reader's dimmed trailing-context preview at sentence ends. */
    bool isSentenceEnd = false;
    int wordStart = 0;
    int wordCount = 0;
};
