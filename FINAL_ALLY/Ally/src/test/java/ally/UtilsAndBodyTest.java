package ally;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.List;

class UtilsAndBodyTest {


    @Test
    void round2KeepsTwoDecimals() {
        assertEquals(3.14, Utils.round2(3.14159));
        assertEquals(0.3, Utils.round2(0.1 + 0.2));
    }

    @Test
    void totalWorksForAnyNumberType() {
        assertEquals(6.0, Utils.total(List.of(1, 2, 3)));
        assertEquals(4.0, Utils.total(List.of(1.5, 2.5)));
        assertEquals(0.0, Utils.total(List.of()));
    }

    @Test
    void newestFirstSortsByIdDescending() {
        Models.Entity a = new Models.Entity();
        Models.Entity b = new Models.Entity();
        Models.Entity c = new Models.Entity();
        a.id = 1;
        b.id = 3;
        c.id = 2;
        List<Models.Entity> sorted = Utils.newestFirst(List.of(a, b, c));
        assertEquals(List.of(3L, 2L, 1L), List.of(sorted.get(0).id, sorted.get(1).id, sorted.get(2).id));
    }

    @Test
    void lastNKeepsTheEndOfTheList() {
        assertEquals(List.of(4, 5), Utils.lastN(List.of(1, 2, 3, 4, 5), 2));
        assertEquals(List.of(1, 2), Utils.lastN(List.of(1, 2), 10));
    }

    @Test
    void truncateCutsLongText() {
        assertEquals("abc", Utils.truncate("abcdef", 3));
        assertEquals("ab", Utils.truncate("ab", 3));
    }


    @Test
    void positiveAcceptsNumbersAndNumberStrings() {
        Body body = new Body("{\"a\": 12.5, \"b\": \"7\"}");
        assertEquals(12.5, body.positive("a"));
        assertEquals(7, body.positive("b"));
    }

    @Test
    void positiveRejectsZeroNegativeAndText() {
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": 0}").positive("a"));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": -3}").positive("a"));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": \"abc\"}").positive("a"));
        assertThrows(IllegalArgumentException.class, () -> new Body("{}").positive("a"));
    }

    @Test
    void numberRejectsNaNInfinityAndHugeValues() {
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": \"NaN\"}").number("a", 0));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": \"Infinity\"}").number("a", 0));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"a\": 1e30}").number("a", 0));
    }

    @Test
    void dateMustLookLikeIsoDate() {
        assertEquals("2026-11-18", new Body("{\"d\": \"2026-11-18\"}").date("d", null));
        assertNull(new Body("{\"d\": \"\"}").date("d", null));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"d\": \"18/11/2026\"}").date("d", null));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"d\": \"2026-02-31\"}").date("d", null));
    }

    @Test
    void oneOfIsNotCaseSensitiveAndRejectsOthers() {
        assertEquals("LENT", new Body("{\"x\": \"lent\"}").oneOf("x", "LENT", "LENT", "BORROWED"));
        assertEquals("BORROWED", new Body("{}").oneOf("x", "BORROWED", "LENT", "BORROWED"));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"x\": \"gift\"}").oneOf("x", "LENT", "LENT", "BORROWED"));
    }

    @Test
    void textChecksLengthAndRequiredValues() {
        assertEquals("hello", new Body("{\"t\": \"  hello  \"}").text("t", 10));
        assertThrows(IllegalArgumentException.class, () -> new Body("{\"t\": \"hello world\"}").text("t", 5));
        assertThrows(IllegalArgumentException.class, () -> new Body("{}").text("t", 5));
    }

    @Test
    void brokenJsonIsABadRequestNotACrash() {
        assertThrows(IllegalArgumentException.class, () -> new Body("{bad"));
        assertThrows(IllegalArgumentException.class, () -> new Body("[1, 2]"));
        assertDoesNotThrow(() -> new Body(""));
    }
}
