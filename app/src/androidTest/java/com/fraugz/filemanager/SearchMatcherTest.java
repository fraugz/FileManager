package com.fraugz.filemanager;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class SearchMatcherTest {

    @Test
    public void plainTextIgnoresCaseAndTreatsRegexSymbolsLiterally() {
        SearchMatcher matcher = SearchMatcher.create("Foto.", false);

        assertTrue(matcher.matches("mi FOTO.jpg"));
        assertFalse(matcher.matches("mi fotos.jpg"));
    }

    @Test
    public void expressionIsFoundAnywhereInTheNameIgnoringCase() {
        SearchMatcher matcher = SearchMatcher.create("^img_\\d{4}\\.(jpg|png)$", true);

        assertTrue(matcher.matches("IMG_2024.JPG"));
        assertFalse(matcher.matches("IMG_20240101.jpg"));
        assertTrue(SearchMatcher.create("\\d{8}", true).matches("IMG_20240101.jpg"));
        assertTrue(SearchMatcher.create("^árbol", true).matches("ÁRBOL genealógico.pdf"));
    }

    @Test
    public void invalidExpressionIsReportedInsteadOfMatchingNothing() {
        assertThrows(IllegalArgumentException.class, () -> SearchMatcher.create("foto(", true));
    }

    @Test(timeout = 60000)
    public void expressionTooLargeToCompileIsReportedAsInvalid() {
        assertThrows(IllegalArgumentException.class,
                () -> SearchMatcher.create("((a{1000}){1000}){1000}", true));
    }

    @Test(timeout = 5000)
    public void expressionThatMakesBacktrackingEnginesHangAnswersAtOnce() {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < 60; i++) name.append('a');
        name.append("!.txt");

        assertFalse(SearchMatcher.create("(a+)+$", true).matches(name.toString()));
    }
}
