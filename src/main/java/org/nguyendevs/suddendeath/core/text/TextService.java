package org.nguyendevs.suddendeath.core.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders legacy/MiniMessage text to Adventure components with a bounded cache.
 * The legacy-to-MiniMessage conversion and the four regex passes run once per
 * distinct input string instead of on every send.
 */
public final class TextService {

    private static final int MAX_CACHE_ENTRIES = 2048;
    private static final Map<String, Component> CACHE = new ConcurrentHashMap<>();

    private TextService() {
    }

    public static Component render(String str) {
        if (str == null || str.isEmpty()) {
            return Component.empty();
        }
        Component cached = CACHE.get(str);
        if (cached != null) {
            return cached;
        }
        Component parsed = parse(str);
        if (CACHE.size() >= MAX_CACHE_ENTRIES) {
            CACHE.clear();
        }
        CACHE.put(str, parsed);
        return parsed;
    }

    public static List<Component> renderList(List<String> list) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        List<Component> rendered = new ArrayList<>(list.size());
        for (String line : list) {
            rendered.add(render(line));
        }
        return rendered;
    }

    private static Component parse(String str) {
        str = str.replace('§', '&');

        char[] chars = str.toCharArray();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] == '&' && i + 1 < chars.length) {
                char code = Character.toLowerCase(chars[i + 1]);
                String tag = switch (code) {
                    case '0' -> "<black>";
                    case '1' -> "<dark_blue>";
                    case '2' -> "<dark_green>";
                    case '3' -> "<dark_aqua>";
                    case '4' -> "<dark_red>";
                    case '5' -> "<dark_purple>";
                    case '6' -> "<gold>";
                    case '7' -> "<gray>";
                    case '8' -> "<dark_gray>";
                    case '9' -> "<blue>";
                    case 'a' -> "<green>";
                    case 'b' -> "<aqua>";
                    case 'c' -> "<red>";
                    case 'd' -> "<light_purple>";
                    case 'e' -> "<yellow>";
                    case 'f' -> "<white>";
                    case 'k' -> "<obfuscated>";
                    case 'l' -> "<bold>";
                    case 'm' -> "<strikethrough>";
                    case 'n' -> "<underlined>";
                    case 'o' -> "<italic>";
                    case 'r' -> "<reset>";
                    default -> null;
                };
                if (tag != null) {
                    builder.append(tag);
                    i++;
                    continue;
                }
            }
            builder.append(chars[i]);
        }

        String parsed = builder.toString();
        parsed = parsed.replaceAll("&#([A-Fa-f0-9]{6})", "<#$1>");
        parsed = parsed.replaceAll("</#[A-Fa-f0-9]{6}>", "</color>");
        parsed = parsed.replaceAll("<#([A-Fa-f0-9]{6})>", "<color:#$1>");
        parsed = parsed.replaceAll("</#([A-Fa-f0-9]{6})>", "</color>");

        return MiniMessage.miniMessage().deserialize(parsed)
                .decoration(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
