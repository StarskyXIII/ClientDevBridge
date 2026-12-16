package org.cyclops.clientdevbridge.handler;

import com.google.gson.JsonParser;
import org.cyclops.clientdevbridge.protocol.Params;
import org.cyclops.clientdevbridge.protocol.RpcException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InputHandlerTest {

    @Test
    void acceptsOnlyThreeModifierBits() {
        assertEquals(7, InputHandler.modifiers(new Params(JsonParser.parseString(
                "{\"modifiers\":7}").getAsJsonObject())));
        for (String value : new String[] { "-1", "8", "1.5" }) {
            var params = new Params(JsonParser.parseString("{\"modifiers\":" + value + "}").getAsJsonObject());
            assertEquals(-32602, assertThrows(RpcException.class, () -> InputHandler.modifiers(params)).getCode());
        }
    }

    @Test
    void resolvesOnlyNamedChordKeysInOrder() {
        assertArrayEquals(new int[] { 341, 65, 51 }, InputHandler.chordKeys(JsonParser.parseString(
                "{\"keys\":[\"LEFT_CONTROL\",\"A\",\"GLFW_KEY_3\"]}").getAsJsonObject()));
        for (String keys : new String[] { "[]", "[65]", "[\"3\"]", "[\"65\"]", "[\"６５\"]", "[\"٣\"]", "[\"A\",\"GLFW_KEY_A\"]" }) {
            var raw = JsonParser.parseString("{\"keys\":" + keys + "}").getAsJsonObject();
            assertEquals(-32602, assertThrows(RpcException.class, () -> InputHandler.chordKeys(raw)).getCode());
        }
    }

}
