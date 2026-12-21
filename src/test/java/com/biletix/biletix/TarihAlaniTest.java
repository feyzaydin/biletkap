package com.biletix.biletix;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class TarihAlaniTest {
    @Test void olmayanGunReddedilir() {
        assertEquals(LocalDate.of(2003, 8, 15), Ui.tarihCoz("15.08.2003"));
        assertNull(Ui.tarihCoz("31.02.2003"));
        assertNull(Ui.tarihCoz("15.8"));
    }
}
