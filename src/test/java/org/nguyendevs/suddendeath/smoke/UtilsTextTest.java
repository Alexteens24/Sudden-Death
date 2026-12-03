package org.nguyendevs.suddendeath.smoke;

import org.junit.jupiter.api.Test;
import org.nguyendevs.suddendeath.Utils.Utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UtilsTextTest {

    @Test
    void intToRoman_standardValues() {
        assertEquals("I", Utils.intToRoman(1));
        assertEquals("IV", Utils.intToRoman(4));
        assertEquals("IX", Utils.intToRoman(9));
        assertEquals("XIV", Utils.intToRoman(14));
        assertEquals("XLIV", Utils.intToRoman(44));
        assertEquals("CDXCIX", Utils.intToRoman(499));
    }

    @Test
    void intToRoman_outOfRange() {
        assertEquals(">499", Utils.intToRoman(0));
        assertEquals(">499", Utils.intToRoman(-3));
        assertEquals(">499", Utils.intToRoman(500));
    }

    @Test
    void caseOnWords_capitalizesEachWord() {
        assertEquals("Blood Moon", Utils.caseOnWords("blood moon"));
        assertEquals("Meteor Rain", Utils.caseOnWords("meteor rain"));
        assertEquals("", Utils.caseOnWords(""));
    }

    @Test
    void lowerCaseId_replacesUnderscores() {
        assertEquals("blood-moon", Utils.lowerCaseId("BLOOD_MOON"));
        assertEquals("", Utils.lowerCaseId(null));
    }
}
