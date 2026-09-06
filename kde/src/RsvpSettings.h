#pragma once

/** User-tunable RSVP playback settings, equivalent to Reedy's speed/appearance options. */
struct RsvpSettings {
    int wordsPerMinute = 300;
    int chunkSize = 1;
    double sentenceEndPauseMultiplier = 2.5;
    double commaPauseMultiplier = 1.5;
    double paragraphPauseMultiplier = 3.0;
    int longWordThreshold = 7;
    double longWordExtraMillisPerChar = 15.0;

    /** Base per-word delay implied by wordsPerMinute, before punctuation/length adjustments. */
    double baseDelayMillisPerWord() const { return 60000.0 / wordsPerMinute; }
};
