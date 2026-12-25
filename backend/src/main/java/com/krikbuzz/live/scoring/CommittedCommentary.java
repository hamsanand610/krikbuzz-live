package com.krikbuzz.live.scoring;

/** In-process notification when AI commentary is ready for a committed delivery. */
public record CommittedCommentary(String type, String matchId, long seq, String text, String provider) {}
