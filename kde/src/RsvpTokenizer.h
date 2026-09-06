#pragma once

#include <QList>
#include <QString>

#include "RsvpChunk.h"
#include "RsvpSettings.h"

/** Splits raw text into timed RsvpChunks according to RsvpSettings. */
namespace RsvpTokenizer {

QList<RsvpChunk> tokenize(const QString &text, const RsvpSettings &settings);

/**
 * Classic RSVP pivot-letter heuristic: the shorter the word, the closer the
 * pivot sits to its start; longer words pivot a little past their center.
 */
int computeOrpIndex(const QString &word);

} // namespace RsvpTokenizer
