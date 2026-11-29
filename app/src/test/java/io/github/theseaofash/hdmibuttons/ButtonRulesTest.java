package io.github.theseaofash.hdmibuttons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

/** Lines captured verbatim from a Fire TV Stick 4K Max (AFTKRT), Fire OS 8.1.8.6, US remote. */
public class ButtonRulesTest {

    static final String PRIME = "11-27 14:10:58.859  1000   679   911 I ActivityTaskManager: START u0 {act=android.intent.action.VIEW dat=amzns://apps/android?p=com.amazon.firebat&libraryItemId=deeplink_prime_video&libraryItemType=SHORTCUT flg=0x10000000 cmp=com.amazon.venezia/.pdi.AppLaunchActivity (has extras)} from uid 1000";
    static final String NETFLIX = "11-27 14:11:09.770  1000   679   911 I ActivityTaskManager: START u0 {act=android.intent.action.VIEW dat=amzns://apps/android?asin=B00OGRMULA&clickStreamReftag=r_btn_app_1 flg=0x10000000 cmp=com.amazon.venezia/.pdi.AppLaunchActivity (has extras)} from uid 1000";
    static final String DISNEY = "11-27 14:11:19.136  1000   679   911 I ActivityTaskManager: START u0 {act=android.intent.action.VIEW dat=amzns://apps/android?asin=B07Y8SJGCV&clickStreamReftag=r_btn_app_12 flg=0x10000000 cmp=com.amazon.venezia/.pdi.AppLaunchActivity (has extras)} from uid 1000";
    static final String PEACOCK = "11-27 14:11:29.277  1000   679   911 I ActivityTaskManager: START u0 {act=android.intent.action.VIEW dat=amzns://apps/android?asin=B08BG9MPT9&clickStreamReftag=r_btn_app_77 flg=0x10000000 cmp=com.amazon.venezia/.pdi.AppLaunchActivity (has extras)} from uid 1000";
    static final String STORE_DETAILS = "11-27 14:10:59.457  1000   679  4227 I ActivityTaskManager: START u0 {flg=0x8080000 cmp=com.amazon.venezia/.details.AppDetailsActivity (has extras)} from uid 10201";
    static final String HOME_AMAZON = "11-27 14:11:07.738  1000   679   719 I ActivityTaskManager: START u0 {act=android.intent.action.MAIN cat=[android.intent.category.HOME] flg=0x10000100 cmp=com.amazon.tv.launcher/.ui.HomeActivity_vNext (has extras)} from uid 0";
    static final String HOME_LAUNCHER = "11-27 14:11:07.987  1000   679  7155 I ActivityTaskManager: START u0 {act=android.intent.action.MAIN cat=[android.intent.category.HOME,android.intent.category.LEANBACK_LAUNCHER] flg=0x10220000 pkg=com.spocky.projengmenu cmp=com.spocky.projengmenu/.ui.home.MainActivity (has extras)} from uid 10158";
    static final String KEY_INTERSTITIAL = "11-27 14:41:24.045  1000   681   911 I ActivityTaskManager: START u0 {flg=0x10000000 cmp=com.amazon.tv.keypolicymanager/.interstitial.AppInterstitial} from uid 1000";
    static final String NETFLIX_DIRECT = "11-27 15:00:00.000  1000   679   911 I ActivityTaskManager: START u0 {act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10000000 cmp=com.netflix.ninja/.MainActivity (has extras)} from uid 1000";

    private static String marker(String line) {
        return ButtonRules.markerOf(ButtonRules.parse(line));
    }

    @Test
    public void markersForTheFourButtons() {
        assertEquals("lib:deeplink_prime_video", marker(PRIME));
        assertEquals("tag:r_btn_app_1", marker(NETFLIX));
        assertEquals("tag:r_btn_app_12", marker(DISNEY));
        assertEquals("tag:r_btn_app_77", marker(PEACOCK));
    }

    @Test
    public void unknownButtonsStillGetALearnableMarker() {
        assertEquals("tag:r_btn_app_19", marker(NETFLIX.replace("r_btn_app_1 ", "r_btn_app_19 ")));
        assertEquals("lib:deeplink_something", marker(PRIME.replace("deeplink_prime_video", "deeplink_something")));
    }

    @Test
    public void appStoreLinksThatAreNotButtonsAreIgnored() {
        assertNull(marker(NETFLIX.replace("r_btn_app_1 ", "home_row_3 ")));
        assertNull(marker(NETFLIX.replace("&clickStreamReftag=r_btn_app_1", "")));
        assertNull(marker(PRIME.replace("libraryItemId=deeplink_prime_video", "libraryItemId=abc")));
    }

    @Test
    public void installedAppLaunchedDirectly() {
        assertEquals("app:com.netflix.ninja", marker(NETFLIX_DIRECT));
        String tile = NETFLIX_DIRECT.replace("category.LAUNCHER]", "category.LEANBACK_LAUNCHER]").replace("from uid 1000", "from uid 10158");
        assertNull(marker(tile));
        String leanbackFromSystem = NETFLIX_DIRECT.replace("category.LAUNCHER]", "category.LEANBACK_LAUNCHER]");
        assertNull(marker(leanbackFromSystem));
    }

    @Test
    public void ignoresOtherStarts() {
        assertNull(marker(STORE_DETAILS));
        assertNull(marker(HOME_AMAZON));
        assertNull(marker(HOME_LAUNCHER));
        assertNull(marker(KEY_INTERSTITIAL));
    }

    @Test
    public void ignoresLookalikeLinesNotWrittenBySystemServer() {
        String spoof = NETFLIX.replace("  1000   679   911 I", " 10158  5000  5000 I");
        assertNotNull(ButtonRules.parse(spoof));
        assertNull(marker(spoof));
    }

    @Test
    public void ignoresSameLinkOpenedByAnotherApp() {
        assertNull(marker(NETFLIX.replace("from uid 1000", "from uid 2000")));
        assertNull(marker(PEACOCK.replace("from uid 1000", "from uid 10158")));
        assertNull(marker(NETFLIX_DIRECT.replace("from uid 1000", "from uid 10158")));
    }

    @Test
    public void acceptsSystemAsWriterName() {
        assertEquals("tag:r_btn_app_77", marker(PEACOCK.replace(".277  1000   679", ".277 system   679")));
    }

    @Test
    public void defaultsAndLabels() {
        assertEquals(Integer.valueOf(1), ButtonRules.DEFAULT_MAPPINGS.get(marker(PRIME)));
        assertEquals(Integer.valueOf(2), ButtonRules.DEFAULT_MAPPINGS.get(marker(NETFLIX)));
        assertEquals(Integer.valueOf(2), ButtonRules.DEFAULT_MAPPINGS.get(marker(NETFLIX_DIRECT)));
        assertEquals(Integer.valueOf(3), ButtonRules.DEFAULT_MAPPINGS.get(marker(DISNEY)));
        assertEquals(Integer.valueOf(4), ButtonRules.DEFAULT_MAPPINGS.get(marker(PEACOCK)));
        assertEquals("Disney+", ButtonRules.describe("tag:r_btn_app_12"));
        assertEquals("Button tag:r_btn_app_19", ButtonRules.describe("tag:r_btn_app_19"));
        assertEquals("com.hulu.plus (app)", ButtonRules.describe("app:com.hulu.plus"));
    }

    @Test
    public void parsesFields() {
        ButtonRules.Start s = ButtonRules.parse(PRIME);
        assertNotNull(s);
        assertEquals("11-27 14:10:58.859", s.timestamp);
        assertEquals("1000", s.writerUid);
        assertEquals(1000, s.callerUid);
        assertEquals("com.amazon.venezia/.pdi.AppLaunchActivity", s.component());
        assertNull(ButtonRules.parse("11-27 14:10:58.840  1000   679  7924 I remote_perf: [interceptKeyBeforeQueueing,KEYCODE_XXXX,1,0]"));
        assertNull(ButtonRules.parse(null));
    }

    @Test
    public void destinationIsTheStorePageNotTheTrampoline() {
        assertTrue(ButtonRules.isButtonDestination(ButtonRules.parse(STORE_DETAILS)));
        assertFalse(ButtonRules.isButtonDestination(ButtonRules.parse(NETFLIX)));
        assertFalse(ButtonRules.isButtonDestination(ButtonRules.parse(HOME_LAUNCHER)));
        String uriMatch = STORE_DETAILS.replace(".details.AppDetailsActivity", ".deeplink.UriMatchActivity");
        assertFalse(ButtonRules.isButtonDestination(ButtonRules.parse(uriMatch)));
        assertTrue(ButtonRules.isButtonDestination(ButtonRules.parse(NETFLIX_DIRECT)));
        String otherAppDirect = NETFLIX_DIRECT.replace("com.netflix.ninja/.MainActivity", "com.example.tv/.Main");
        assertTrue(ButtonRules.isButtonDestination(ButtonRules.parse(otherAppDirect)));
    }

    @Test
    public void timestamps() {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        long now = at(utc, 2026, Calendar.NOVEMBER, 27, 14, 11, 10);
        assertEquals(now - 230, ButtonRules.timestampMillis("11-27 14:11:09.770", now, utc));
        long newYear = at(utc, 2027, Calendar.JANUARY, 1, 0, 0, 1);
        assertEquals(newYear - 2000, ButtonRules.timestampMillis("12-31 23:59:59.000", newYear, utc));
        assertEquals(-1, ButtonRules.timestampMillis("garbage", now, utc));
    }

    private static long at(TimeZone tz, int y, int mo, int d, int h, int mi, int s) {
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(y, mo, d, h, mi, s);
        return c.getTimeInMillis();
    }
}
