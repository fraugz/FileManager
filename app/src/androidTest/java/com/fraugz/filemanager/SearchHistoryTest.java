package com.fraugz.filemanager;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class SearchHistoryTest {

    @Test
    public void searchingAgainMovesTheEntryUpInsteadOfRepeatingIt() {
        List<String> history = Arrays.asList("milán", "factura", "img_");

        assertEquals(Arrays.asList("Factura", "milán", "img_"), SearchHistory.withAdded(history, " Factura "));
        assertEquals(history, SearchHistory.withAdded(history, "  "));
    }

    @Test
    public void onlyTheLastSearchesAreKept() {
        List<String> history = new ArrayList<>();
        for (int i = 1; i <= SearchHistory.MAX_ENTRIES + 3; i++) {
            history = SearchHistory.withAdded(history, "busca" + i);
        }

        assertEquals(SearchHistory.MAX_ENTRIES, history.size());
        assertEquals("busca" + (SearchHistory.MAX_ENTRIES + 3), history.get(0));
        assertEquals("busca4", history.get(history.size() - 1));
    }
}
