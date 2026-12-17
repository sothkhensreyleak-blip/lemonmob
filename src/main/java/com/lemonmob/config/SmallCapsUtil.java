package com.lemonmob.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SmallCapsUtil {

    private static final Map<Character, Character> SMALL_CAPS_MAP = new HashMap<>();
    private static final Pattern TAG_PATTERN = Pattern.compile("(<[^>]+>|&[0-9a-fk-orA-FK-OR]|&#[0-9a-fA-F]{6})");
    private static final Pattern HEX_AMP_PATTERN = Pattern.compile("&#([0-9a-fA-F]{6})");

    static {
        SMALL_CAPS_MAP.put('A', 'ᴀ'); SMALL_CAPS_MAP.put('B', 'ʙ');
        SMALL_CAPS_MAP.put('C', 'ᴄ'); SMALL_CAPS_MAP.put('D', 'ᴅ');
        SMALL_CAPS_MAP.put('E', 'ᴇ'); SMALL_CAPS_MAP.put('F', 'ꜰ');
        SMALL_CAPS_MAP.put('G', 'ɢ'); SMALL_CAPS_MAP.put('H', 'ʜ');
        SMALL_CAPS_MAP.put('I', 'ɪ'); SMALL_CAPS_MAP.put('J', 'ᴊ');
        SMALL_CAPS_MAP.put('K', 'ᴋ'); SMALL_CAPS_MAP.put('L', 'ʟ');
        SMALL_CAPS_MAP.put('M', 'ᴍ'); SMALL_CAPS_MAP.put('N', 'ɴ');
        SMALL_CAPS_MAP.put('O', 'ᴏ'); SMALL_CAPS_MAP.put('P', 'ᴘ');
        SMALL_CAPS_MAP.put('Q', 'ǫ'); SMALL_CAPS_MAP.put('R', 'ʀ');
        SMALL_CAPS_MAP.put('S', 'ꜱ'); SMALL_CAPS_MAP.put('T', 'ᴛ');
        SMALL_CAPS_MAP.put('U', 'ᴜ'); SMALL_CAPS_MAP.put('V', 'ᴠ');
        SMALL_CAPS_MAP.put('W', 'ᴡ'); SMALL_CAPS_MAP.put('X', 'x');
        SMALL_CAPS_MAP.put('Y', 'ʏ'); SMALL_CAPS_MAP.put('Z', 'ᴢ');
    }

    public static Component format(String input, boolean applySmallCaps) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        String processed = applySmallCaps ? toSmallCapsPreservingTags(input) : input;
        processed = HEX_AMP_PATTERN.matcher(processed).replaceAll("<#$1>");
        if (processed.contains("&")) {
            Component legacy = LegacyComponentSerializer.legacyAmpersand().deserialize(processed);
            processed = MiniMessage.miniMessage().serialize(legacy).replace("\\<", "<");
        }
        return MiniMessage.miniMessage().deserialize(processed);
    }

    public static String toSmallCapsPreservingTags(String input) {
        if (input == null) return "";
        Matcher matcher = TAG_PATTERN.matcher(input);
        StringBuilder result = new StringBuilder();
        int lastEnd = 0;
        while (matcher.find()) {
            String plain = input.substring(lastEnd, matcher.start());
            result.append(toSmallCaps(plain));
            result.append(matcher.group());
            lastEnd = matcher.end();
        }
        result.append(toSmallCaps(input.substring(lastEnd)));
        return result.toString();
    }

    public static String toSmallCaps(String text) {
        if (text == null) return "";
        StringBuilder builder = new StringBuilder();
        for (char c : text.toUpperCase().toCharArray()) {
            builder.append(SMALL_CAPS_MAP.getOrDefault(c, c));
        }
        return builder.toString();
    }
}
