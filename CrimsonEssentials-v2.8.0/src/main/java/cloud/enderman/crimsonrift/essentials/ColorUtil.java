package cloud.enderman.crimsonrift.essentials;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final LegacyComponentSerializer SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private ColorUtil() {}

    public static Component color(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        Matcher matcher = HEX_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            matcher.appendReplacement(sb, "&x&" + hex.charAt(0) + "&" + hex.charAt(1) +
                    "&" + hex.charAt(2) + "&" + hex.charAt(3) +
                    "&" + hex.charAt(4) + "&" + hex.charAt(5));
        }
        matcher.appendTail(sb);
        return SERIALIZER.deserialize(sb.toString());
    }
}
