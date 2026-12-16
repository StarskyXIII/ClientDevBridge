package org.cyclops.clientdevbridge.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.cyclops.clientdevbridge.mcadapter.ClientState;
import org.cyclops.clientdevbridge.mcadapter.ClientThread;
import net.minecraft.world.InteractionHand;
import org.cyclops.clientdevbridge.mcadapter.Geometry;
import org.cyclops.clientdevbridge.mcadapter.Interaction;
import org.cyclops.clientdevbridge.mcadapter.InputControl;
import org.cyclops.clientdevbridge.mcadapter.Keys;
import org.cyclops.clientdevbridge.mcadapter.McAdapter;
import org.cyclops.clientdevbridge.protocol.Dispatcher;
import org.cyclops.clientdevbridge.protocol.Json;
import org.cyclops.clientdevbridge.protocol.Params;
import org.cyclops.clientdevbridge.protocol.RpcException;

/**
 * {@code input.*}: synthetic mouse and keyboard input.
 *
 * Coordinates default to GUI space, which is the space every widget position in a snapshot is
 * reported in — so a caller can feed a snapshot's numbers straight back without converting.
 *
 * @author rubensworks
 */
public class InputHandler {

    public static void register(Dispatcher dispatcher) {
        dispatcher.register("input.mouseMove", raw -> {
            return ClientThread.run(() -> {
                Point point = point(raw, "x", "y");
                InputControl.mouseMove(point.x(), point.y());
            })
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        dispatcher.register("input.mouseClick", raw -> {
            Params params = new Params(raw);
            int button = mouseButton(params);
            int modifiers = modifiers(params);
            boolean requireScreen = params.getBoolean("requireScreen", false);
            return ClientThread.submit(() -> {
                Point point = point(raw, "x", "y");
                return InputControl.mouseClick(point.x(), point.y(), button, modifiers, requireScreen);
            })
                    .thenCompose(InputHandler::settle);
        });

        dispatcher.register("player.useItem", raw -> {
            Params params = new Params(raw);
            String hand = params.getEnum("hand", "auto", "auto", "main", "off");
            // A screen opened by the server -- which is every container screen, and so most of the
            // interesting ones -- arrives when the OpenScreen packet does, which is not reliably
            // inside the settle window. Checking once after five ticks reported "no screen opened"
            // for an item that had opened one, which is worse than not offering the wait at all.
            int waitScreenTicks = params.getInt("waitScreenTicks", 0);
            return ClientThread.submit(() -> {
                String held = Interaction.describeHeld(InteractionHand.MAIN_HAND);
                String aimedAt = InputControl.aimedAt();
                InputControl.useItem(switch (hand) {
                    case "main" -> InteractionHand.MAIN_HAND;
                    case "off" -> InteractionHand.OFF_HAND;
                    default -> null;
                });
                return held + "\u0000" + aimedAt;
            }).thenCompose(held -> settleInWorld()
                    .thenCompose(ignored -> waitScreenTicks > 0
                            ? McAdapter.tickClock().awaitCondition(
                                    () -> ClientState.screenClass() != null, waitScreenTicks, null)
                            : java.util.concurrent.CompletableFuture.completedFuture(false))
                    .<Object>thenApply(ignored -> {
                JsonObject result = afterInput();
                String[] parts = held.split("\u0000", 2);
                result.addProperty("held", parts[0]);
                // What the player was looking at when the click went out. On 'auto' a block or an
                // entity takes the click first and the item is never reached, exactly as it would
                // be for a player -- so this is the answer to "why did my item do nothing".
                result.addProperty("aimedAt", parts[1]);
                result.addProperty("hand", hand);
                result.addProperty("screenOpened", ClientState.screenClass() != null);
                return result;
            }));
        });

        dispatcher.register("input.slotClick", raw -> {
            Params params = new Params(raw);
            int button = params.getInt("button", 0);
            if (button < 0 || button > 2) {
                throw RpcException.invalidParams("Parameter 'button' must be 0 (left), 1 (right) or "
                        + "2 (middle), but was " + button);
            }
            String type = params.getEnum("type", "pickup",
                    "pickup", "quick_move", "swap", "clone", "throw", "quick_craft", "pickup_all");
            // Either an index, which is what the snapshot reports and so what a caller usually has,
            // or a point, for one working from a screenshot.
            boolean byPoint = !params.has("slot");
            Point point = byPoint ? point(raw, "x", "y") : null;
            return ClientThread.submit(() -> {
                int slot = byPoint
                        ? InputControl.slotAt(point.x(), point.y())
                        : params.getInt("slot");
                InputControl.slotClick(slot, button, type);
                JsonObject result = afterInput();
                result.addProperty("slot", slot);
                result.addProperty("type", type);
                return result;
            });
        });

        dispatcher.register("input.mouseDrag", raw -> {
            Params params = new Params(raw);
            String space = Geometry.requireSpace(params.getString("space", Geometry.SPACE_GUI));
            double[] from = params.getNumberArray("from", 2);
            double[] to = params.getNumberArray("to", 2);
            int button = mouseButton(params);
            int modifiers = modifiers(params);
            int steps = params.getInt("steps", 8);
            // Both ends go through the same check every other input command uses. This one used to
            // convert the coordinates directly, so a drag to 9999,9999 dropped whatever it was
            // carrying on the floor and reported success.
            return ClientThread.run(() -> {
                Point start = point(from[0], from[1], space);
                Point end = point(to[0], to[1], space);
                InputControl.mouseDrag(start.x(), start.y(), end.x(), end.y(), button, steps, modifiers);
            })
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        dispatcher.register("input.scroll", raw -> {
            Params params = new Params(raw);
            int modifiers = modifiers(params);
            boolean requireScreen = params.getBoolean("requireScreen", false);
            double deltaX = params.getDouble("dx", 0);
            double deltaY = params.getDouble("dy");
            return ClientThread.run(() -> {
                Point point = point(raw, "x", "y");
                InputControl.scroll(point.x(), point.y(), deltaX, deltaY, modifiers, requireScreen);
            })
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        // Resolved through toBinding rather than toKeyCode, so the action names reach this too:
        // tapping HOTBAR_3 or USE is a key press like any other, and refusing them here while
        // input.hold accepts them was a distinction with no reason behind it.
        dispatcher.register("input.key", raw -> {
            Params params = new Params(raw);
            JsonElement key = raw.get("key");
            String name = key != null && key.isJsonPrimitive() && key.getAsJsonPrimitive().isNumber()
                    ? String.valueOf(params.getInt("key"))
                    : params.getString("key");
            String action = params.getEnum("action", "tap", "press", "release", "tap");
            int modifiers = modifiers(params);
            boolean requireScreen = params.getBoolean("requireScreen", false);
            return ClientThread.run(() -> InputControl.key(Keys.toBinding(name), action, modifiers, requireScreen))
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        dispatcher.register("input.chord", raw -> {
            int[] keys = chordKeys(raw);
            return ClientThread.run(() -> InputControl.chord(keys)).thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        dispatcher.register("input.type", raw -> {
            String text = new Params(raw).getString("text");
            return ClientThread.run(() -> InputControl.type(text))
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });

        dispatcher.register("input.hold", raw -> {
            Params params = new Params(raw);
            com.mojang.blaze3d.platform.InputConstants.Key key = Keys.toBinding(params.getString("key"));
            int ticks = params.getInt("ticks");
            if (ticks < 1 || ticks > WaitHandler.MAX_TICKS) {
                throw RpcException.invalidParams("Parameter 'ticks' must be between 1 and "
                        + WaitHandler.MAX_TICKS + ", but was " + ticks);
            }
            return ClientThread.run(() -> InputControl.setKeyHeld(key, true))
                    .thenCompose(ignored -> McAdapter.tickClock().afterTicks(ticks))
                    .thenCompose(ignored -> ClientThread.run(() -> InputControl.setKeyHeld(key, false)))
                    .thenCompose(ignored -> ClientThread.submit(InputHandler::afterInput));
        });
    }

    /**
     * Every input method answers with where the client ended up, so the caller can see what its
     * click did without a second round trip.
     */
    /**
     * Reports a click, waiting first if it went to the world.
     *
     * A click on a screen is handled there and then, so reading the state straight afterwards is
     * accurate. A click with no screen open is not: it queues a key binding that Minecraft
     * processes in the next tick, and what that does may itself be a server round trip. Reading
     * immediately reported {@code screen: none} at the moment a click opened one -- true when it
     * was measured, wrong by the time anyone saw it, and indistinguishable from the click having
     * done nothing at all.
     */
    private static java.util.concurrent.CompletableFuture<Object> settle(boolean wentToTheWorld) {
        return wentToTheWorld
                ? settleInWorld().thenCompose(ignored -> ClientThread.<Object>submit(InputHandler::afterInput))
                : ClientThread.<Object>submit(InputHandler::afterInput);
    }

    /** The same five ticks {@code world.use} allows, and for the same server round trip. */
    private static java.util.concurrent.CompletableFuture<Long> settleInWorld() {
        return McAdapter.tickClock().afterTicks(5);
    }

    private static JsonObject afterInput() {
        JsonObject result = Json.object();
        result.addProperty("screenClass", ClientState.screenClass());
        result.add("mouse", Json.arrayOfNumbers(InputControl.getMouseX(), InputControl.getMouseY()));
        return result;
    }

    static int modifiers(Params params) {
        double raw = params.getDouble("modifiers", 0);
        int modifiers = (int) raw;
        if (raw != modifiers || (modifiers & ~7) != 0) {
            throw RpcException.invalidParams("Parameter 'modifiers' must use Shift (1), Ctrl (2), or Alt (4), "
                    + "but was " + raw);
        }
        return modifiers;
    }

    static int[] chordKeys(JsonObject raw) {
        JsonElement keys = raw.get("keys");
        if (keys == null || !keys.isJsonArray() || keys.getAsJsonArray().isEmpty()) {
            throw RpcException.invalidParams("Parameter 'keys' must be a non-empty array of key names, but was " + keys);
        }
        var array = keys.getAsJsonArray();
        var codes = new int[array.size()];
        var unique = new java.util.HashSet<Integer>();
        for (int i = 0; i < array.size(); i++) {
            JsonElement key = array.get(i);
            if (!key.isJsonPrimitive() || !key.getAsJsonPrimitive().isString()) {
                throw RpcException.invalidParams("Expected a key name at keys[" + i + "], but got " + key);
            }
            codes[i] = Keys.toNamedKeyCode(key.getAsString());
            if (!unique.add(codes[i])) {
                throw RpcException.invalidParams("Duplicate chord key " + key);
            }
        }
        return codes;
    }

    private static int mouseButton(Params params) {
        int button = params.getInt("button", 0);
        if (button < 0 || button > 7) {
            throw RpcException.invalidParams("Parameter 'button' must be between 0 and 7, but was " + button);
        }
        return button;
    }

    private record Point(double x, double y) {
    }

    private static Point point(JsonObject raw, String xName, String yName) {
        Params params = new Params(raw);
        String space = Geometry.requireSpace(params.getString("space", Geometry.SPACE_GUI));
        return point(params.getDouble(xName), params.getDouble(yName), space);
    }

    /** Converts a caller's point into GUI space, refusing one that is not on screen. */
    private static Point point(double x, double y, String space) {
        Geometry.requireOnScreen(x, y, space);
        return new Point(Geometry.toGui(x, space), Geometry.toGui(y, space));
    }

}
