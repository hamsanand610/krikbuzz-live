package com.krikbuzz.live.scoring;

/** In-process notification for approved fan chat messages. */
public record CommittedChat(String matchId, Object payload) {}
