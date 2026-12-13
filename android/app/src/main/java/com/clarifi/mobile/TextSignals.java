package com.clarifi.mobile;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** English caption heuristics. The original spelling is kept for every displayed match. */
final class TextSignals {
    private static Pattern pattern(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static final Pattern LINK = pattern("(?<![\\p{L}\\p{N}_])(?:https?://|www\\.)\\S+");
    private static final Pattern WORD = pattern("[\\p{L}\\p{N}]+");
    private static final String TOOL =
            "(?:a\\.?i|artificial\\s+intelligence|midjourney|sora(?: ?2)?|veo(?: ?\\d)?|dall[ -]?e(?: ?\\d)?|" +
            "stable\\s*diffusion|runway(?:ml)?|kling(?: ai)?|pika|adobe firefly|flux|grok(?: imagine)?|" +
            "leonardo(?: ai)?|ideogram|chatgpt|gemini|imagen|luma|suno|udio|elevenlabs|heygen|synthesia)";
    private static final Pattern DISCLOSURE = pattern(
            "\\b(?:made|created|generated|produced|rendered|animated|designed|voiced|composed)\\s+" +
            "(?:(?:entirely|fully|completely)\\s+)?(?:with|using|by|in|via|on)\\s+" + TOOL + "\\b");
    private static final Pattern PHRASE = pattern(
            "\\b(?:ai[\\s\\p{Pd}]+(?:generated|made|created)|ai\\s+(?:art(?:work)?|video|image))\\b");
    private static final Pattern LABEL = pattern(
            "\\b(?:AI\\s+info|Creator\\s+labeled\\s+as\\s+AI[\\s\\p{Pd}]+generated|Altered\\s+or\\s+synthetic\\s+content)\\b");
    private static final Pattern TAG = pattern("#([\\p{L}\\p{N}_]{2,40})(?![\\p{L}\\p{N}_])");
    private static final Set<String> AI_TAGS = new HashSet<>(Arrays.asList(
            "aiart", "aiartwork", "aigenerated", "aigeneratedart", "aigeneratedimage",
            "aivideo", "aivideos", "aiimage", "aiimages", "aiphoto", "aiphotography",
            "aiartist", "aicreator", "aimodel", "aiinfluencer", "aianimation", "aifilm",
            "aimusic", "midjourney", "midjourneyart", "midjourneyai", "stablediffusion",
            "dalle", "dalle3", "sora", "soraai", "veo", "veo3", "kling", "klingai",
            "runwayml", "pikaart", "fluxai", "generativeart", "generativeai", "madewithai",
            "aicontent", "synthography"));
    private static final Pattern NEGATION = pattern(
            "\\b(?:not|never|no|without|zero|isn['’]?t|wasn['’]?t|aren['’]?t|weren['’]?t|didn['’]?t)\\b");
    private static final Pattern QUESTION = pattern(
            "(?:^|[.!?;\\n])\\s*(?:is|are|was|were|could|can|did|has|how|why|what|when|who|where|which)\\b|" +
            "\\b(?:whether|wonder(?:ing)? if|might (?:have been|be)|may (?:have been|be)|possibly|maybe)\\b");
    private static final Pattern CLAUSE = pattern("[.!?;。！？]|\\b(?:but|however|instead)\\b");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    final boolean containsLink;
    final int words;
    final String disclosure;
    final String phrase;
    final String label;
    final Map<String, String> tags = new LinkedHashMap<>();

    TextSignals(String input) {
        String text = LINK.matcher(input).replaceAll(" · ");
        containsLink = !text.equals(input);
        int count = 0;
        for (String token : WHITESPACE.split(text)) {
            if (WORD.matcher(token).find()) count++;
        }
        words = count;

        disclosure = firstStatement(DISCLOSURE, text);
        Matcher labels = LABEL.matcher(text);
        label = labels.find() ? labels.group() : null;
        // A label and its embedded "AI-generated" are a single clue.
        phrase = firstStatement(PHRASE, LABEL.matcher(text).replaceAll(" · "));
        Matcher tag = TAG.matcher(text);
        while (tag.find() && tags.size() < 10) {
            String key = tag.group(1).toLowerCase(Locale.ROOT);
            if (AI_TAGS.contains(key) && !tags.containsKey(key)) tags.put(key, tag.group());
        }
    }

    private static String firstStatement(Pattern pattern, String text) {
        Matcher match = pattern.matcher(text);
        while (match.find()) {
            // Keep wrapped OCR lines together, but stop at a new sentence or contrasting clause.
            String before = text.substring(Math.max(0, match.start() - 96), match.start());
            Matcher boundary = CLAUSE.matcher(before);
            int start = 0;
            while (boundary.find()) start = boundary.end();
            String context = before.substring(start);
            if (NEGATION.matcher(context).find() || QUESTION.matcher(context).find()) continue;

            String after = text.substring(match.end(), Math.min(text.length(), match.end() + 120));
            // A final dot in A.I. can precede a question mark rather than end a sentence.
            if (match.group().toLowerCase(Locale.ROOT).endsWith("a.i") && after.startsWith(".")) {
                if (after.substring(1).trim().startsWith("?")) continue;
            }
            int end = 0;
            while (end < after.length() && ".!。！;\\n".indexOf(after.charAt(end)) < 0) end++;
            String tail = after.substring(0, end);
            if (tail.contains("?") || tail.contains("？") || after.trim().startsWith("?")) continue;
            return WHITESPACE.matcher(match.group()).replaceAll(" ");
        }
        return null;
    }
}
