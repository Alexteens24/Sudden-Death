package org.nguyendevs.suddendeath.core.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextServiceTest {

    @Test
    void legacyColorCodesAreTranslated() {
        Component component = TextService.render("&cHello");
        assertEquals("Hello", PlainTextComponentSerializer.plainText().serialize(component));
        String mini = MiniMessage.miniMessage().serialize(component).toLowerCase();
        assertTrue(mini.contains("red"), mini);
    }

    @Test
    void sectionSignIsAccepted() {
        assertEquals("Hi", PlainTextComponentSerializer.plainText().serialize(TextService.render("§aHi")));
    }

    @Test
    void hexColorsAreTranslated() {
        String mini = MiniMessage.miniMessage().serialize(TextService.render("&#FF0000Hi")).toLowerCase();
        assertTrue(mini.contains("#ff0000"), mini);
    }

    @Test
    void resultIsCached() {
        assertSame(TextService.render("&aCached"), TextService.render("&aCached"));
    }

    @Test
    void emptyInputsReturnEmptyComponent() {
        assertEquals(Component.empty(), TextService.render(null));
        assertEquals(Component.empty(), TextService.render(""));
    }
}
