package com.krikbuzz.live.chat;

import com.krikbuzz.live.ai.AiProvider;
import java.text.Normalizer;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * M5 layered moderation pipeline:
 * 1. Input validation and Unicode NFKC normalisation + zero-width stripping.
 * 2. Deterministic abuse detection (English, Tamil, Tanglish profanity/threats/harassment).
 * 3. Genuine local LLM classification via AiProvider (strict GBNF ALLOW | BLOCK).
 * 4. Strict verdict parsing; fail-closed Unavailable on outage, timeout, or invalid output.
 */
@Component
public class ChatModeration {
    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]");
    private static final Pattern BLOCKED_EN = Pattern.compile(
            "\\b(fuck\\w*|shit\\w*|bitch\\w*|asshole\\w*|bastard\\w*|dick\\w*|cunt\\w*|whore\\w*|slut\\w*|"
                    + "nigger\\w*|faggot\\w*|retard\\w*|kys|kill\\s+yourself|die\\s+now|go\\s+die|"
                    + "kill\\s+you|hate\\s+you|murder\\s+you|i\\s+will\\s+beat\\s+you|trash\\s+human|"
                    + "idiot\\w*|moron\\w*|scam\\w*|stupid\\s+loser|useless\\s+dog|piece\\s+of\\s+shit)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BLOCKED_TA_TANGLISH = Pattern.compile(
            "(?:\\b(?:punda\\w*|pundai\\w*|thevdiya\\w*|thevidiya\\w*|otha\\w*|oombu\\w*|mairu\\w*|"
                    + "mayiru\\w*|sunni\\w*|koothi\\w*|koodhi\\w*|loosu\\w*|naaye|naye|panni\\w*|"
                    + "savuda|sethudu|kolraen|kolluven|kollaporen|thayoli\\w*|poda\\s+loosu|poda\\s+panni|"
                    + "poda\\s+naaye|nee\\s+oru\\s+loosu|unna\\s+koll\\w*|poi\\s+saav\\w*|naasama\\w*|"
                    + "kevalama\\w*|adippen|adichiduv\\w*|vettuv\\w*|saavuda)\\b"
                    + "|புண்டை|தேவிடியா|ஓத்த|ஊம்பு|மயிர்|சுண்ணி|கூதி|தாயோளி|லூசுப்?|"
                    + "செத்துடு|கொல்வேன்|கொல்லப்போறேன்|அடிப்பேன்|வெட்டுவேன்|சாவுடா|நாசமா|கேவலமான|"
                    + "போடா\\s+நாயே|நாய்)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static class Unavailable extends RuntimeException {}

    private final Semaphore slots = new Semaphore(2, true);
    private final AiProvider provider;

    @Autowired
    public ChatModeration(AiProvider provider) {
        this.provider = provider;
    }

    public static String sanitizeUnicode(String raw) {
        String nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        return ZERO_WIDTH.matcher(nfkc).replaceAll("").replaceAll("\\s+", " ").strip();
    }

    static String normalize(String text) {
        return sanitizeUnicode(text).toLowerCase(Locale.ROOT)
                .replace('0', 'o')
                .replace('1', 'i')
                .replace('3', 'e')
                .replace('4', 'a')
                .replace('5', 's')
                .replace('@', 'a')
                .replace('$', 's')
                .replaceAll("[._*\\-]+", "");
    }

    public boolean isAllowed(String rawText) {
        if (rawText == null || rawText.isBlank()) return false;
        String clean = sanitizeUnicode(rawText);
        if (clean.isEmpty()) return false;
        String norm = normalize(clean);

        // Layer 2: deterministic abuse check before spending LLM capacity.
        if (BLOCKED_EN.matcher(clean).find() || BLOCKED_EN.matcher(norm).find()) return false;
        if (BLOCKED_TA_TANGLISH.matcher(clean).find() || BLOCKED_TA_TANGLISH.matcher(norm).find()) return false;

        // Layer 3: genuine LLM classification with strict ALLOW | BLOCK grammar.
        if (provider == null) throw new Unavailable();
        boolean acquired = false;
        try {
            acquired = slots.tryAcquire(250, TimeUnit.MILLISECONDS);
            if (!acquired) throw new Unavailable();
            String rawVerdict = provider.moderateMessage(clean);
            return parseVerdict(rawVerdict);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new Unavailable();
        } catch (Unavailable u) {
            throw u;
        } catch (Exception failure) {
            throw new Unavailable();
        } finally {
            if (acquired) slots.release();
        }
    }

    public static boolean parseVerdict(String rawVerdict) {
        if (rawVerdict == null) throw new Unavailable();
        return switch (rawVerdict.strip()) {
            case "ALLOW" -> true;
            case "BLOCK" -> false;
            default -> throw new Unavailable();
        };
    }
}
