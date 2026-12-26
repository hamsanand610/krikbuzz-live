package com.krikbuzz.live.scoring;

import java.util.List;

/** Broadcast event emitted when a completed innings summary is persisted. */
public record CommittedSummary(
        String type,
        String matchId,
        int cycle,
        int innings,
        String teamName,
        String score,
        String overs,
        String status,
        String provider,
        String narrative,
        List<Highlight> highlights) {
    public record Highlight(String kind, String title, String detail) {}
}
