package io.oranix.sudoku;

import org.junit.Test;
import static org.junit.Assert.*;

public class ClassicInputTest {
    // Obtained from the repository's own SudokuGenerator.generatePuzzleFromSeed
    // via docs/audit-2026-11-02/algorithm-build.cjs, without the Android generator.
    @Test public void seedsReplayTheExactHarmonyCluesAndSolutions() {
        checkSeed("2:rot180:691463012",
                "000050000000680109400290800007000501892513746105000900006039004709026000000070000",
                "968351427273684159451297863637942581892513746145768932516839274789426315324175698");
        checkSeed("3:rot90:513",
                "805000004014000920093080756000219000008307400000854000976040530081000640500000109",
                "865792314714536928293481756457219863128367495639854271976148532381925647542673189");
        checkSeed("4:mirror:127",
                "502000804000605000360000025407208609000000000206109408730000086000701000804000907",
                "572913864148625793369847125417238659983564271256179438731492586695781342824356917");
        checkSeed("1:none:0",
                "080504070510078090004000000020100900749863015136250000400036109000012084090405637",
                "682594371513678492974321856825147963749863215136259748458736129367912584291485637");
        checkSeed("5:none:325000",
                "570001000000000020001002008300789100706000000000030004603000000000900030400007900",
                "572841693864593721931672458345789162726415389189236574693158247217964835458327916");
    }

    private static void checkSeed(String seed, String clues, String answer) {
        Game game = ClassicInput.parse(seed, 0);
        assertEquals(seed.charAt(0) - '1', game.difficulty);
        assertImported(game, 9, clues, answer);
    }

    private static void assertImported(Game game, int side, String clues, String solution) {
        Game saved = Game.deserialize(game.serialize());
        assertEquals(side, saved.size);
        assertEquals(0, saved.variant);
        assertEquals(-1, saved.libraryIndex);
        assertEquals(clues, ClassicInput.clues(saved));
        for (int i = 0; i < side * side; i++) assertEquals(solution.charAt(i) - '0', saved.answer(i));
        saved.hint();
        assertEquals(clues, ClassicInput.clues(saved));
    }

    @Test public void gridsAcceptDotsZerosCommentsAndTextBorders() {
        Game small = ClassicInput.parse("# Example\n4 . | 1 .\n1 . | 4 3\n----+----\n0 1 | 0 4\n3 4 | 0 0", 3);
        assertEquals(3, small.difficulty);
        assertImported(small, 4, "4010104301043400", "4312124321343421");
        assertImported(ClassicInput.parse("...26126...5...62.6.41...1.342.32..6", 2), 6,
                "000261260005000620604100010342032006", "345261261435153624624153516342432516");
        String clues = "000050000000680109400290800007000501892513746105000900006039004709026000000070000";
        assertImported(ClassicInput.parse(clues, 4), 9, clues,
                "968351427273684159451297863637942581892513746145768932516839274789426315324175698");
    }

    @Test public void ambiguousAndImpossiblePuzzlesAreRejected() {
        invalid("1...............");  // Multiple completions.
        invalid("................");
        invalid("123....4........");  // The first row needs 4 in an occupied column.
        invalid("11..............");  // Repeated clue.
        invalid("4312124321343421");  // Already solved.
        invalid("5.1.1.43.1.434..");  // Outside the digit range.
        invalid("0:rot90:513");
        invalid("3:notasymmetry:513");
        invalid("2:none:2147483648");
        invalid("4");
        invalid("");
        invalid(new String(new char[4097]).replace('\0', '.'));
    }

    private static void invalid(String raw) {
        assertThrows(IllegalArgumentException.class, () -> ClassicInput.parse(raw, 0));
    }
}
