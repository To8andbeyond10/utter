package com.clarifi.mobile;

/** Shared by the Android JVM suite and the SDK-free command line smoke check. */
public final class CaptionChecks {
    private static void check(boolean ok, String caseName) {
        if (!ok) throw new AssertionError(caseName);
    }

    public static void main(String[] args) {
        String[] uncertain = {
            "Was it made with AI?", "Was this made with AI", "How was this made with Sora 2",
            "This wasn’t made with AI", "This isn’t AI-generated", "not\nmade with AI",
            "I wonder if it was made with Midjourney", "Is this AI-generated?",
            "AI-generated？", "Could this be made with Sora", "Maybe made with AI",
            "Made with AI\n?", "This is not AI art", "Not generated using Sora 2",
            "This is handmade", "I was made with air", "https://example.com/ai-generated/#Sora",
            "How to tell if this was made with AI", "Made with A.I.?", "not AI‑generated",
            "I didn't say this was made with AI", "No AI-generated video here",
            "Is it true this was made with\nAI?"
        };
        String[] statements = {
            "Video generated using Sora 2", "Created with Midjourney", "Made with A.I.",
            "Made with AI. What do you think?", "Made\nwith AI", "Created by ChatGPT",
            "Not a photo, but made with AI", "No filters. Made with Sora",
            "Was it made with AI? Yes, generated using Sora 2.", "I made this. Voiced by ElevenLabs",
            "Made with artificial intelligence", "Animated using Veo 3", "Produced with Suno"
        };
        for (String input : uncertain) {
            TextSignals result = new TextSignals(input);
            check(result.disclosure == null && result.phrase == null && result.tags.isEmpty(), input);
        }
        for (String input : statements) check(new TextSignals(input).disclosure != null, input);
        TextSignals mixed = new TextSignals("#AIArt #aiart #Sora #Midjourney https://example.com/#Veo");
        check(mixed.containsLink && mixed.words == 4 && mixed.tags.size() == 3, "mixed caption");
        check("#AIArt".equals(mixed.tags.get("aiart")), "preserve spelling");
        TextSignals label = new TextSignals("Creator labeled as AI-generated");
        check(label.label != null && label.phrase == null, "overlapping label");
        check(new TextSignals("AI‑generated").phrase != null, "nonbreaking hyphen");
        check(new TextSignals("www.example.com/post").words == 0, "bare www link");
        check(new TextSignals("  \n · ").words == 0, "empty OCR");
        check(new TextSignals("AI\ninfo").label != null, "wrapped label");
        check(new TextSignals("#aigeneratedfoo").tags.isEmpty(), "whole tag");
        System.out.println((uncertain.length + statements.length + 8) + " caption cases passed");
    }
}
