package io.github.theseaofash.hdmibuttons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class GoveeClientTest {

    @Test
    public void buildsHdmiSourceRequest() {
        String body = GoveeClient.buildBody("H6604", "AA:BB:CC:DD:EE:FF:00:11", 3, "req-1");
        assertEquals("{\"requestId\":\"req-1\",\"payload\":{\"sku\":\"H6604\",\"device\":\"AA:BB:CC:DD:EE:FF:00:11\","
                + "\"capability\":{\"type\":\"devices.capabilities.mode\",\"instance\":\"hdmiSource\",\"value\":3}}}", body);
    }

    @Test
    public void logGroupCheck() {
        // Groups lines captured from the app process without and with log access.
        assertFalse(LogAccess.hasGroup(" 3003 9997 20268 50268 ", 1007));
        assertTrue(LogAccess.hasGroup("\t1007 3003 9997 20268 50268 ", 1007));
        assertFalse(LogAccess.hasGroup(" 10071 3003", 1007));
    }

    @Test
    public void escapesJson() {
        assertEquals("a\\\"b\\\\c\\n", GoveeClient.json("a\"b\\c\n"));
    }

    @Test
    public void readsGoveeResult() {
        assertTrue(GoveeClient.responseOk(200, "{\"requestId\":\"x\",\"msg\":\"success\",\"code\":200,\"capability\":{}}"));
        assertTrue(GoveeClient.responseOk(200, "{\"code\": 200, \"msg\": \"success\"}"));
        assertFalse(GoveeClient.responseOk(200, "{\"code\":400,\"msg\":\"Parameter value out of range\"}"));
        assertFalse(GoveeClient.responseOk(401, "{\"code\":401,\"message\":\"Invalid API Key\"}"));
        assertFalse(GoveeClient.responseOk(200, null));
    }

    @Test
    public void findsDevicesThatCanSwitchHdmi() throws Exception {
        String body = "{\"code\":200,\"message\":\"success\",\"data\":["
                + "{\"sku\":\"H6604\",\"device\":\"AA:BB:CC:DD:EE:FF:00:11\",\"deviceName\":\"TV Backlight\",\"type\":\"devices.types.light\","
                + "\"capabilities\":[{\"type\":\"devices.capabilities.on_off\",\"instance\":\"powerSwitch\"},"
                + "{\"type\":\"devices.capabilities.mode\",\"instance\":\"hdmiSource\",\"parameters\":{\"dataType\":\"ENUM\","
                + "\"options\":[{\"name\":\"HDMI 1\",\"value\":1},{\"name\":\"HDMI 2\",\"value\":2}]}}]},"
                + "{\"sku\":\"H6008\",\"device\":\"11:22:33:44:55:66:77:88\",\"deviceName\":\"Bulb\","
                + "\"capabilities\":[{\"type\":\"devices.capabilities.mode\",\"instance\":\"nightlightScene\"}]}]}";
        List<GoveeClient.Device> devices = GoveeClient.parseDevices(body);
        assertEquals(2, devices.size());
        assertEquals("H6604", devices.get(0).sku);
        assertEquals("AA:BB:CC:DD:EE:FF:00:11", devices.get(0).id);
        assertEquals("TV Backlight", devices.get(0).name);
        assertTrue(devices.get(0).hdmiSource);
        assertFalse(devices.get(1).hdmiSource);
        assertEquals(0, GoveeClient.parseDevices("{\"code\":200,\"data\":[]}").size());
    }
}
