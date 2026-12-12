package com.lucicorp.payverify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.lucicorp.payverify.util.PhoneUtils;

import org.junit.Test;

public class PhoneUtilsTest {

    @Test
    public void maskedValueIsUnchanged() {
        assertEquals("0799***215", PhoneUtils.canonicalMask("0799***215"));
    }

    @Test
    public void lowercaseAndUppercaseXMasksNormaliseToStars() {
        assertEquals("0799***215", PhoneUtils.canonicalMask("0799xxx215"));
        assertEquals("0799***215", PhoneUtils.canonicalMask("0799 XXX 215"));
    }

    @Test
    public void everyFullNumberFormMapsToTheSameMask() {
        assertEquals("0788***805", PhoneUtils.canonicalMask("788348805"));
        assertEquals("0788***805", PhoneUtils.canonicalMask("0788348805"));
        assertEquals("0788***805", PhoneUtils.canonicalMask("254788348805"));
        assertEquals("0788***805", PhoneUtils.canonicalMask("+254788348805"));
        assertEquals("0111***222", PhoneUtils.canonicalMask("111000222"));
    }

    @Test
    public void unrecognisedValuesAreReturnedNormalisedButUnchanged() {
        assertEquals("ACC12345", PhoneUtils.canonicalMask("ACC 12345"));
        assertEquals("12345", PhoneUtils.canonicalMask("12345"));
        assertEquals("", PhoneUtils.canonicalMask(null));
    }

    @Test
    public void detectsFullKenyanMobileNumbersOnly() {
        assertTrue(PhoneUtils.isKenyanMobile("254788348805"));
        assertTrue(PhoneUtils.isKenyanMobile("0748774643"));
        assertFalse(PhoneUtils.isKenyanMobile("0799***215"));
        assertFalse(PhoneUtils.isKenyanMobile("ACC 12345"));
        assertFalse(PhoneUtils.isKenyanMobile("254288348805"));
    }

    @Test
    public void sameMaskedComparesCanonicalForms() {
        assertTrue(PhoneUtils.sameMasked("0788***805", "788348805"));
        assertTrue(PhoneUtils.sameMasked("0788XXX805", "0788***805"));
        assertFalse(PhoneUtils.sameMasked("0788***805", "0788***806"));
    }

    @Test
    public void emptyValuesNeverMatch() {
        assertFalse(PhoneUtils.sameMasked("", ""));
        assertFalse(PhoneUtils.sameMasked(null, null));
    }
}
