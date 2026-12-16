package org.cyclops.clientdevbridge.mcadapter;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.cyclops.clientdevbridge.mcadapter.mixin.KeyboardAccess;
import org.cyclops.clientdevbridge.mcadapter.mixin.MouseAccess;
import org.cyclops.clientdevbridge.protocol.RpcException;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

public final class NativeInput {

    private static final ThreadLocal<State> STATE = new ThreadLocal<>();

    private NativeInput() {
    }

    static void move(double x, double y) {
        scoped(0, () -> movePointer(x, y));
    }

    static void click(Screen screen, double x, double y, int button, int modifiers) {
        scoped(modifiers, () -> {
            movePointer(x, y);
            requireSameScreen(screen, "click");
            withButton(button, modifiers, () -> {});
        });
    }

    static void drag(Screen screen, double fromX, double fromY, double toX, double toY,
                     int button, int steps, int modifiers) {
        requireActiveForDrag(Minecraft.getInstance().isWindowActive());
        scoped(modifiers, () -> {
            movePointer(fromX, fromY);
            requireSameScreen(screen, "drag");
            withButton(button, modifiers, () -> {
                for (int step = 0; step < steps; step++) {
                    requireSameScreen(screen, "drag");
                    double progress = (step + 1.0) / steps;
                    movePointer(fromX + (toX - fromX) * progress, fromY + (toY - fromY) * progress);
                }
                requireSameScreen(screen, "drag");
            });
        });
    }

    static void requireActiveForDrag(boolean active) {
        if (!active) {
            throw RpcException.illegalState("Activate the client window before dragging.");
        }
    }

    static void scroll(Screen screen, double x, double y, double dx, double dy, int modifiers) {
        scoped(modifiers, () -> {
            movePointer(x, y);
            requireSameScreen(screen, "scroll");
            ((MouseAccess) Minecraft.getInstance().mouseHandler).cdb$scroll(Geometry.window().getWindow(), dx, dy);
        });
    }

    static void key(int key, String action, int modifiers) {
        scoped(modifiers, () -> {
            switch (action) {
                case "press" -> keyEvent(key, GLFW.GLFW_PRESS);
                case "release" -> keyEvent(key, GLFW.GLFW_RELEASE);
                default -> dispatchChord(new int[] { key }, () -> true,
                        code -> keyEvent(code, GLFW.GLFW_PRESS),
                        code -> keyEvent(code, GLFW.GLFW_RELEASE));
            }
        });
    }

    static void chord(int[] keys) {
        Screen screen = ClientState.screen();
        scoped(0, () -> dispatchChord(keys, () -> ClientState.screen() == screen,
                code -> keyEvent(code, GLFW.GLFW_PRESS), code -> keyEvent(code, GLFW.GLFW_RELEASE)));
    }

    static void type(Screen screen, String text) {
        scoped(0, () -> {
            long handle = Geometry.window().getWindow();
            dispatchText(text, () -> ClientState.screen() == screen,
                    codePoint -> ((KeyboardAccess) Minecraft.getInstance().keyboardHandler).cdb$type(handle, codePoint, 0));
        });
    }

    static void dispatchText(String text, BooleanSupplier sameScreen, IntConsumer type) {
        var points = text.codePoints().iterator();
        while (points.hasNext()) {
            requireSameScreen(sameScreen.getAsBoolean(), "typing");
            type.accept(points.nextInt());
        }
    }

    private static void movePointer(double x, double y) {
        Window window = Geometry.window();
        MouseAccess mouse = (MouseAccess) Minecraft.getInstance().mouseHandler;
        mouse.cdb$move(window.getWindow(), x * window.getScreenWidth() / window.getGuiScaledWidth(),
                y * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private static void withButton(int button, int modifiers, Runnable whilePressed) {
        long handle = Geometry.window().getWindow();
        MouseAccess mouse = (MouseAccess) Minecraft.getInstance().mouseHandler;
        try {
            mouse.cdb$press(handle, button, GLFW.GLFW_PRESS, modifiers);
            whilePressed.run();
        } finally {
            mouse.cdb$press(handle, button, GLFW.GLFW_RELEASE, modifiers);
        }
    }

    private static void requireSameScreen(Screen screen, String action) {
        requireSameScreen(ClientState.screen() == screen, action);
    }

    private static void requireSameScreen(boolean sameScreen, String action) {
        if (!sameScreen) {
            throw RpcException.illegalState("Screen changed during " + action + ".");
        }
    }

    private static void keyEvent(int key, int action) {
        State state = STATE.get();
        if (action == GLFW.GLFW_PRESS) {
            state.held().add(key);
        } else {
            state.held().remove(key);
        }
        int modifiers = state.modifiers();
        for (int held : state.held()) {
            modifiers |= modifierFor(held);
        }
        Minecraft.getInstance().keyboardHandler.keyPress(Geometry.window().getWindow(), key,
                GLFW.glfwGetKeyScancode(key), action, modifiers);
    }

    static void dispatchChord(int[] keys, BooleanSupplier sameScreen, IntConsumer press, IntConsumer release) {
        int attempted = 0;
        Throwable dispatchFailure = null;
        try {
            while (attempted < keys.length) {
                requireSameScreen(sameScreen.getAsBoolean(), "chord");
                press.accept(keys[attempted++]);
            }
        } catch (RuntimeException | Error e) {
            dispatchFailure = e;
            throw e;
        } finally {
            // A callback may throw after updating vanilla state. Keep releasing the earlier keys.
            RuntimeException failure = null;
            while (attempted > 0) {
                try {
                    release.accept(keys[--attempted]);
                } catch (RuntimeException e) {
                    if (failure == null) {
                        failure = e;
                    } else if (failure != e) {
                        failure.addSuppressed(e);
                    }
                }
            }
            if (failure != null) {
                if (dispatchFailure == null) {
                    throw failure;
                }
                if (dispatchFailure != failure) {
                    dispatchFailure.addSuppressed(failure);
                }
            }
        }
    }

    private static int modifierFor(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> Keys.MOD_SHIFT;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> Keys.MOD_CONTROL;
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> Keys.MOD_ALT;
            default -> 0;
        };
    }

    /** Returns null outside a synthetic callback, leaving vanilla to read the physical keyboard. */
    public static Boolean modifierState(int modifier) {
        State state = STATE.get();
        if (state == null) {
            return null;
        }
        return (state.modifiers() & modifier) != 0
                || state.held().stream().anyMatch(key -> modifierFor(key) == modifier);
    }

    public static Boolean keyState(int key) {
        State state = STATE.get();
        if (state == null) {
            return null;
        }
        int modifier = modifierFor(key);
        if (state.held().contains(key)) {
            return true;
        }
        return modifier == 0 ? null : (state.modifiers() & modifier) != 0;
    }

    private static void scoped(int modifiers, Runnable action) {
        State previous = STATE.get();
        STATE.set(new State(modifiers, new HashSet<>()));
        try {
            action.run();
        } finally {
            if (previous == null) {
                STATE.remove();
            } else {
                STATE.set(previous);
            }
        }
    }

    private record State(int modifiers, Set<Integer> held) {
    }

}
