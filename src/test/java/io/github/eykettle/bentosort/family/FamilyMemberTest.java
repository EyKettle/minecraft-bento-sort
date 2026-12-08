package io.github.eykettle.bentosort.family;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class FamilyMemberTest {

    @Test
    void aWildcardIsAnchoredInTheDefaultNamespace() {
        FamilyMember banners = FamilyMember.parse("*_banner");
        assertTrue(banners.matches(ItemId.parse("white_banner"), Set.of()));
        assertFalse(banners.matches(ItemId.parse("white_banner_pattern"), Set.of()));
        assertFalse(banners.matches(ItemId.parse("other:white_banner"), Set.of()));
        assertEquals(FamilyMember.parse("minecraft:*_banner").selectorKey(), banners.selectorKey());
    }

    @Test
    void questionMarkConsumesOneCharacterAndStarCanConsumeNone() {
        FamilyMember pattern = FamilyMember.parse("mod?:a*b_?");
        assertTrue(pattern.matches(ItemId.parse("mod1:ab_2"), Set.of()));
        assertTrue(pattern.matches(ItemId.parse("mod1:acbcb_2"), Set.of()));
        assertFalse(pattern.matches(ItemId.parse("mod:ab_2"), Set.of()));
        assertFalse(pattern.matches(ItemId.parse("mod11:ab_2"), Set.of()));
        assertFalse(pattern.matches(ItemId.parse("mod1:ab_22"), Set.of()));
    }

    @Test
    void aNamespaceWildcardDoesNotSearchThePath() {
        FamilyMember ingots = FamilyMember.parse("*:iron_ingot");
        assertTrue(ingots.matches(ItemId.parse("another.mod:iron_ingot"), Set.of()));
        assertFalse(ingots.matches(ItemId.parse("iron_ingot:gold_ingot"), Set.of()));
        assertFalse(ingots.matches(ItemId.parse("mod:iron_ingot/piece"), Set.of()));
    }

    @Test
    void aTagPatternMatchesOnlyTagsOnTheItem() {
        FamilyMember ingots = FamilyMember.parse("#c:ingots/*");
        assertTrue(ingots.matches(ItemId.parse("iron_ingot"), Set.of("c:ingots/metals/iron")));
        assertFalse(ingots.matches(ItemId.parse("c:ingots/iron"), Set.of()));
        assertFalse(ingots.matches(ItemId.parse("iron_ingot"), Set.of("forge:ingots/iron")));
    }

    @Test
    void charactersOutsideTheRegistryGrammarDoNotBecomePatterns() {
        for (String invalid : Set.of("#", "#:tag*", "namespace*:", "a:b:c", "A:*", "a:b+[c]",
                "a/b:*", "..:*", "a:two words")) {
            assertThrows(IllegalArgumentException.class, () -> FamilyMember.parse(invalid), invalid);
        }
        assertFalse(FamilyMember.parse("b*").matches(ItemId.parse("Banner"), Set.of()));
        assertFalse(FamilyMember.parse("a.b").matches(ItemId.parse("axb"), Set.of()));
        assertTrue(FamilyMember.parse("a.b").matches(ItemId.parse("a.b"), Set.of()));
    }
}
